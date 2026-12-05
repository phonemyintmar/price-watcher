# U5 — Alert engine, scheduler, daily summary

## Goal
Make alerts actually fire. After every check (manual or scheduled), evaluate the item's rules with transition-based dedup and send messages through a `Notifier` interface. Run checks on a schedule driven by the stored schedule settings. Send a daily summary. U6 will plug a Telegram notifier in; here the default notifier just logs.

## Read first
- .lead/plan.md (user decisions: dedup, daily summary, scheduler)
- .lead/tasks/U1..U4 Worker reports (check-pipeline hook from U2, rule/silence read API from U3, schedule read API from U4, alert-state columns from U1)
- .lead/research/domain-rules.md (alert model, health/parser-broken)
- backend/CLAUDE.md; docs/ files listed in plan.md

## Alert rules (user-confirmed semantics)
- AT_OR_BELOW_TARGET: needs item target price; fires when price goes from > target (or unknown/never alerted) to <= target; re-arms once price goes back above target.
- ALL_TIME_LOW: fires only when the new price is strictly lower than every previously seen price (first-ever observation does not fire).
- BACK_IN_STOCK: fires once per out-of-stock → in-stock transition (requires a previous out-of-stock observation).
- PERCENT_DROP (percent X, may have several): fires when new price <= previous observed price × (1 − X/100).
- PRICE_INCREASE: fires when new price > previous observed price.
- Scraper broken (built-in, not a rule, always on): when an item returns no price twice in a row, notify; once per streak; re-arms after a successful price. Not silenced by mute/snooze (it's an operator alert) — document this choice.
- Disabled rules don't fire. Muted / currently-snoozed items don't send price alerts, but alert state must still advance (so unmuting doesn't replay stale alerts).
- Messages: concise, include item id, title, platform, old→new price in THB, target, and the URL.

## Requirements
1. `Notifier` interface (send text to all recipients) + logging implementation as default bean (U6 replaces it with Telegram when a real token is configured).
2. Alert evaluator as a pure, well-tested component (input: item, rules, previous state/observation, new observation → list of alerts + new state), plus a service wired to U2's check hook that persists state and calls the notifier. Notifier failures must not break the check pipeline.
3. Scheduler: periodically checks all items based on schedule settings (interval hours, jitter, sale-mode hourly); re-reads settings each cycle so PUT /api/settings/schedule takes effect without restart. Must be disable-able via config (and disabled in tests). Avoid overlapping runs.
4. Daily summary at configurable local time (default 09:00 Asia/Bangkok, via config): per item current price, lowest seen, target, and a flag for items needing attention (parser broken / removed / stale); sent through the Notifier. Keep the summary formatter reusable (U6's /list uses similar data).
5. Tests: exhaustive evaluator unit tests for each rule and the dedup/re-arm transitions, mute/snooze, scraper-broken streak; scheduler interval calculation; summary formatting. `./mvnw clean verify` green on JDK 25.
6. Smoke: start the app with a short interval / forced mock outcomes (via config) and confirm alerts are logged; stop it; clean up test rows.

## Finish with
After implementing and verifying, run the /document-changes skill (docs: alert semantics, dedup, scheduler, daily summary, config keys). Then append your detailed report to this file.

---
## Worker report

**Status: DONE** (2026-12-05). Not committed. `cd backend && JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 bash mvnw -B clean verify`
→ BUILD SUCCESS, **136 tests** (was 105), 0 failures/errors/skips. **No schema change** (U1's `item_alert_state` columns
sufficed). Dev DB after tests + smoke: `watched_item` 0 rows.

### Files (backend/src/main/java/com/pm/price_watcher/)
- New `alert/Notifier` (interface, `void send(String text)` = to all recipients) and `alert/LoggingNotifier`
  (`@Component @ConditionalOnExpression("'${price-watcher.telegram.token:}'.isBlank()")`, logs at INFO).
- New `alert/Alert` (record `type, percent`; enum `Type` = the 5 rule kinds + `SCRAPER_BROKEN`), `alert/AlertState`
  (record mirror of `item_alert_state`; `from(entity)` / `applyTo(entity)` — never writes `consecutive_no_price`, the
  pipeline owns it), `alert/AlertEvaluator` (pure static `evaluate(item, rules, state, current, silenced) →
  Evaluation(alerts, state)`), `alert/AlertMessages` (one text per check; helpers `itemLine`, `target`, `thb`,
  `platform`), `alert/AlertService` + `AlertServiceImpl` (`@EventListener` on `ItemCheckedEvent` inside the check tx:
  evaluate, save state, send via `TransactionSynchronization.afterCommit`, exceptions from the notifier caught+logged).
- New `alert/DailySummary` (pure formatter; `itemLines(ItemSummary, ItemHealth)` reusable for /list),
  `alert/DailySummaryService` + `Impl` (`build()`, `send()`; uses `ItemService.listWithLowestSeen()` + `healthAll()`,
  date in `price-watcher.zone`).
- New `schedule/SchedulerProperties` (`price-watcher.scheduler.enabled`, `.tick`), `schedule/CheckScheduler`
  (+ static `nextRunAt(lastRunAt, EffectiveSchedule, jitterFraction)`), `schedule/CheckSchedulerImpl` (`synchronized
  runIfDue()`; re-reads `ScheduleService.effective()` every tick; lastRunAt in memory, initialised from the latest item
  `lastCheckedAt`; run = `ItemService.checkAll()`), `schedule/SchedulingConfig` (`@EnableScheduling`,
  `@ConditionalOnBooleanProperty(price-watcher.scheduler.enabled, matchIfMissing)`, `SchedulingConfigurer`: fixed-delay
  tick + `CronTrigger` for the summary at `telegram.daily-summary-time` in `zone`; Boot's single `scheduling-1` thread).
- `src/main/resources/application.yaml`: + `price-watcher.scheduler.enabled: true`, `tick: 1m`.
- New `src/test/resources/config/application.yaml`: `price-watcher.scheduler.enabled: false` (classpath:/config/
  overrides classpath:/application.yaml; only on the test classpath) → no background jobs in tests.

### Semantics decided (documented in docs/ALERTS.md)
- Transitions use `item_alert_state`, not `event.previous`. Only priced checks touch price state; no-price / removed /
  fetch-error checks leave it alone.
- Sold-out prices never fire price alerts (but become the baseline). Target condition = in stock && price <= target,
  so selling out re-arms the target alert (deliberate: "buyable at target" is the event). Target may fire on the first
  check (incl. add).
- ATL: `last_alerted_all_time_low` repurposed as "lowest in-stock price seen" (matches the app's in-stock-only ATL);
  first in-stock price sets it without firing; strictly lower fires.
- BACK_IN_STOCK needs a previous priced sold-out check (first check sold-out then in stock fires).
- PERCENT_DROP: `price*100 <= prev*(100-percent)` exact, inclusive, per rule; PRICE_INCREASE: price > prev. Prev =
  last priced check (kept across no-price checks).
- Scraper broken: fires once when the item is PARSER_BROKEN and `scraper_broken_alerted` false; cleared whenever the
  streak is 0. **Not silenced by mute/snooze** (operator alert). REMOVED listings never alert (never PARSER_BROKEN).
- Silenced: no rule alerts, state still advances (no replay on unmute). Disabled rules: no fire, state advances.
  Duplicate rules collapse to one alert.
- Daily summary sent regardless of mute; missed summaries (app down) are not caught up.

### Tests (new, 31)
- `alert/AlertEvaluatorTests` (18): target crossing/inclusive/re-arm/no repeat, first-check target, no target,
  sold-out re-arm, no-price/fetch-error gaps; ATL first-observation no-fire, equal no-fire, strictly-new-low, in-stock
  only; back-in-stock once per out→in, first check sold-out, no-price row ignored; percent drop boundaries (inclusive,
  9.99%), vs previous check, several percents; price increase; sold-out baseline; disabled rules; all rules together
  in rule order + dedupe; silence + no replay; scraper-broken once per streak, re-arm after price, not silenced, removed
  resets / never fires; first no-price check state.
- `alert/AlertTextTests` (4): alert message exact text (all headlines, sizes, no target/old price, scraper broken),
  daily summary exact text incl. sold out, unknown prices, every attention status, kept removed not flagged, 0/1 items.
- `alert/AlertServiceTests` (6, real DB, not transactional, deletes rows): add fires target not ATL then ATL once,
  state persisted; scraper-broken once while muted and muted price drop not sent; notifier throwing doesn't break add
  or check and state commits; rolled-back check sends nothing and keeps state; daily summary through notifier;
  `SchedulingConfig` absent in tests.
- `schedule/CheckSchedulerTests` (3): nextRunAt math (jitter bounds, fractional interval, sale mode); runIfDue with
  mutable clock (first run after one interval, settings switch to sale mode applies on next tick); restart continues
  from the latest lastCheckedAt.
- Smoke (local profile, tick 5s): add with target 99999 logged "Target price reached; Back in stock" (first check was
  sold out); with `last_checked_at` set 6h back and no-price-probability=1, a scheduled run happened on the first tick
  and a manual check logged the scraper-broken message; daily summary logged at the configured minute with
  "Needs attention: Can't read page". App stopped, row deleted.

### Docs (/document-changes ran)
- New `docs/ALERTS.md`: check→alert flow (in-tx state, after-commit send, failure isolation), rule table with dedup /
  re-arm columns, silencing + scraper-broken choice, Notifier contract + bean condition, scheduler (tick, re-read,
  jitter, lastRunAt init, single thread), daily summary content/timing, test switch + smoke recipe.
- `docs/OVERVIEW.md`: status line + docs map entry. `docs/BACKEND.md`: layout lines, config rows `scheduler.enabled`,
  `scheduler.tick`, summary time zone, non-transactional AlertServiceTests note. `docs/DATABASE.md`: item_alert_state
  ATL column meaning. `docs/CHECK_PIPELINE.md`: pointer to ALERTS.md. `docs/DOMAIN_RULES.md`: backend-only alert rules bullet.

### Facts for U6
- Interface: `com.pm.price_watcher.alert.Notifier#send(String text)` — plain text, must go to **all**
  `price-watcher.telegram.allowed-chat-ids`. Callers already catch RuntimeException, but a Telegram impl should still
  handle per-chat failures itself (one bad chat shouldn't skip the rest).
- Plugging in: add `TelegramNotifier implements Notifier` as `@Component
  @ConditionalOnExpression("!'${price-watcher.telegram.token:}'.isBlank()")` (the inverse of `LoggingNotifier`'s
  condition) so exactly one Notifier bean exists. Tests run with a blank token → LoggingNotifier.
- Sending is synchronous on the checking thread (after commit); keep Telegram HTTP timeouts short.
- Config keys: `price-watcher.telegram.token`, `.allowed-chat-ids`, `.daily-summary-time` (existing,
  `PriceWatcherProperties.Telegram`), `price-watcher.zone`, `price-watcher.scheduler.enabled|tick` (new,
  `SchedulerProperties`). If U6 adds its own long-poll background thread, gate it so tests don't start it (tests already
  have blank token; `src/test/resources/config/application.yaml` is the place for test-only overrides).
- Reusable for /list, /show: `DailySummary.itemLines(ItemSummary, ItemHealth)`, `AlertMessages.itemLine/target/thb/platform`.
  `DailySummaryService.build()` could back a `/summary` command.

### Deviations / notes
- Sold-out handling for price rules and target re-arm on sell-out are my decisions (brief silent); documented.
- Pre-U5 state rows (none in dev DB) start with an empty ATL baseline; no backfill from history.
- Manual checks don't move the scheduler's `lastRunAt`; scheduler and a manual "check now" of the same item can still
  interleave (U2 M6, unchanged).
