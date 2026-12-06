# Alerts, scheduled checks and the daily summary (backend)

How a check turns into a notification, when checks run on their own, and the daily summary. Code:
`backend/.../alert/` (engine, texts, notifier) and `backend/.../schedule/` (scheduler). Checks themselves are in
CHECK_PIPELINE.md.

## Flow of one check

1. `ItemCheckService.check` (manual "check now", "check all", the scheduler, or the initial check on add) records
   the result, bumps/resets `item_alert_state.consecutive_no_price`, and publishes `ItemCheckedEvent` inside its
   transaction.
2. `AlertServiceImpl.onItemChecked` — a plain `@EventListener`, so it runs **in the same transaction** — loads the
   item's `item_alert_state` row (no row = nothing ever recorded → nothing to do), its enabled rules
   (`AlertRuleService.enabledRules`) and `item.silencedAt(now)`, and calls the pure `AlertEvaluator.evaluate`.
3. The new state is written to the row (it commits or rolls back with the check).
4. If any alert fired, one message per check (`AlertMessages.format`: every alert headline, `#id title [size]
   (Platform)`, `old → new` price in ฿, target, url) is handed to the `Notifier` from a
   `TransactionSynchronization.afterCommit` callback: a rolled-back check never notifies, and a notifier exception
   is caught and logged, never failing or rolling back the check. Sending is synchronous on the checking thread
   (a manual check's HTTP response waits for it).

Transitions are based on `item_alert_state`, **not** on `ItemCheckedEvent.previous` (that may be a no-price row).

## Rule semantics (`AlertEvaluator`)

Price rules only look at checks that found a price ("priced checks"); no-price checks and checks that recorded
nothing (removed listing, fetch error) leave the price state untouched. A price found while **sold out never fires
a price alert** but still becomes the baseline.

| Alert | Fires when | Dedup / re-arm (state column) |
|---|---|---|
| `AT_OR_BELOW_TARGET` | in stock and price ≤ target, and that was not true at the last priced check | `target_condition_active`; re-arms when the price goes above target **or the item sells out**. Can fire on the first check (incl. add). No target → never. |
| `ALL_TIME_LOW` | in stock and price strictly below the lowest in-stock price seen before | `last_alerted_all_time_low` holds the lowest in-stock price seen (updated even when the rule is off / silenced). The first in-stock price only sets it — never fires. |
| `BACK_IN_STOCK` | last priced check sold out, this one in stock | `last_in_stock`; unknown (first check) never fires. A no-price row's stock flag is ignored. |
| `PERCENT_DROP` (each rule) | in stock and price ≤ previous priced check's price × (1 − percent/100), exact BigDecimal, inclusive | `last_observed_price`; compared with the previous check, so a slow slide of small steps never fires |
| `PRICE_INCREASE` | in stock and price > previous priced check's price | `last_observed_price`; fires on every rise |
| scraper broken (built in, always on) | the item is `PARSER_BROKEN` (2 no-price checks in a row) and not yet alerted for this streak | `scraper_broken_alerted`; cleared whenever `consecutive_no_price` is 0 (price found, listing removed). A REMOVED listing never becomes PARSER_BROKEN, so it never alerts. |

- Disabled rules never fire; state still advances. Duplicate rules of a kind produce one alert.
- **Muted / snoozed** (`silencedAt(now)`): no rule alerts, but state still advances, so unmuting never replays
  what happened meanwhile (only new transitions fire).
- **Scraper broken ignores mute/snooze on purpose**: it is an operator alert about the watcher itself, not about the
  price the user silenced.
- Items whose state row predates the engine (U2-era dev data) start with an empty baseline: their next priced check
  only sets the all-time-low baseline.

## Notifier

`alert/Notifier.send(String text)` = send one plain-text message to every recipient (Telegram: all
`price-watcher.telegram.allowed-chat-ids`). `TelegramNotifier` is the bean when the bot is on
(`@Conditional(TelegramBotCondition.class)`: enabled + real-looking token, see TELEGRAM.md); otherwise
`LoggingNotifier` (logs at INFO, `TelegramBotCondition.Off`), so exactly one `Notifier` bean exists. Callers catch and
log `RuntimeException`s from `send`; `TelegramNotifier` also isolates per-chat failures.

## Scheduled checks (`schedule/CheckSchedulerImpl`)

`SchedulingConfig` (`@EnableScheduling`, skipped entirely when `price-watcher.scheduler.enabled=false`) registers two
jobs, each on its own thread, so a long check run cannot delay the summary:

- a fixed-delay tick every `price-watcher.scheduler.tick` (default 1 m) calling `runIfDue()`: due when
  `now ≥ lastRunAt + interval + jitter`, with `ScheduleService.effective()` **re-read every tick** (PUT schedule or
  sale mode on/off/expiry applies within one tick, also to the run already being waited for). Jitter is drawn once per
  run as a fraction of the current [min, max] range. A run calls `ItemService.checkAll()` (one transaction per item,
  failures logged per item). `lastRunAt` is in memory; on the first tick after start it is the latest
  `lastCheckedAt` of any item (or now), so a restart does not trigger an immediate run and does not reset the cycle.
  Manual checks don't move it. Runs on Spring Boot's single `scheduling-1` thread with a fixed delay, so check runs never overlap.
- the daily summary: a `CronTrigger` at `price-watcher.telegram.daily-summary-time` (default 09:00) in
  `price-watcher.zone` (default Asia/Bangkok). Missed while the app was down = skipped (no catch-up). Runs on a
  dedicated single-thread `ThreadPoolTaskScheduler` (`daily-summary-1`), owned by `SchedulingConfig` and shut down in
  its `destroy()`. It is deliberately **not** a bean: any `TaskScheduler` bean would replace Boot's auto-configured
  scheduler and pull the check tick onto the same thread again. The summary may therefore run concurrently with a
  check run (it only reads; each check item is its own transaction). `SchedulingConfigTests` blocks a check run and
  asserts the summary still fires on the other thread.

## Daily summary (`DailySummary.format`)

Built from `ItemService.listWithLowestSeen()` + `healthAll()`: a header with the local date, item count and how
many need attention, then per item `#id title [size] (Platform)`, `now ฿x (sold out) · lowest ฿y · target ฿z`, and
`Needs attention: <HEALTH_LABEL>` when `HealthClassifier.needsAttention` (stale, can't read page, removed and not
kept). Sent regardless of mute/snooze. `DailySummary.itemLines` is reusable for a list command.

## Tests and smoke

`src/test/resources/config/application.yaml` sets `price-watcher.scheduler.enabled: false` for every test
(`classpath:/config/` overrides `classpath:/application.yaml`), so no background job runs during tests.
`AlertServiceTests` is not `@Transactional` (after-commit sending needs real commits) and deletes its items.
Manual smoke: start with `-Dspring-boot.run.arguments="--price-watcher.scheduler.tick=5s
--price-watcher.telegram.daily-summary-time=HH:MM --price-watcher.mock-scraper.no-price-probability=1"`; set an
item's `last_checked_at` back past the interval before starting to make a run due at once.
