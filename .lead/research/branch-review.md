# Branch review: origin/claude/awesome-meitner-slakvx (read-only)

Reviewed at C:\...\price-watcher-review (detached on the branch). Code and docs were read, but the tests were NOT run
here (docker/Postgres is not running on this machine). The 164/164 claim is unverified by this review.
Paths below are relative to backend/src/main/java/com/pm/price_watcher/ unless noted.

## Pass/fail

| Req | Result | Evidence |
|---|---|---|
| R1 endpoints | PASS (spot check) | #9/#23 DealController:21,27. #11/12 AlertRuleController:27,33 (raw JsonNode body, frontend messages, AlertRuleServiceImpl:48-96). #13-15 ItemController:96-111, ItemServiceImpl:229-255 ("Snooze for 1 to 365 whole days.", 404 before 400, unmute clears snooze). #18-21 CompareGroupController:30-46 (204 on delete), CompareGroupServiceImpl:84-104 (messages match the contract). #24-26 SessionController:24-35 (404 "Unknown platform X."). #27/28 ScheduleController:24,30, ScheduleServiceImpl:62-86 (check order matches the contract). Only the handlers and service code were read, not every error body. |
| R2 Telegram transport | PASS | Long poll TelegramPollerImpl:59, HttpTelegramClient:56. TelegramBotCondition:25-36 turns it off for a blank or placeholder token, and then LoggingNotifier is the bean. The poller only calls handler.handle(text) (TelegramPollerImpl:86) and has no command logic. |
| R3 commands | PASS | BotCommandHandlerImpl:67-75 (/add, /show, /list, /remove, /history). /add goes through ItemService.add, so short links are resolved and saved (:128-134). /list shows now, lowest and target via DailySummary.itemLines. /history is text plus a sparkline (:140-160). |
| R4 allow-list | PASS | TelegramPollerImpl:73-77 ignores other chats and logs the id. TelegramNotifier:30-38 sends to all allowed chats and isolates per-chat failures. The daily summary uses the same Notifier. |
| R5 alerts | PASS | AlertEvaluator:55-86. The target alert fires on a transition and re-arms. ATL needs a strictly lower price and the first observation never fires it (lowest==null). Back in stock fires only after lastInStock==FALSE. Scraper-broken fires once per streak (:78-85). PERCENT_DROP and PRICE_INCREASE compare with last_observed_price. Muted/snoozed suppresses rule alerts but the state still advances (:62, :74). Scraper-broken ignores mute (documented decision). |
| R6 daily summary | PASS | SchedulingConfig:41-43 (CronTrigger, zone = Asia/Bangkok, default 09:00 from application.yaml). |
| R7 scheduler | PASS | CheckSchedulerImpl:46-60 re-reads effective() every tick. It is synchronized and runs as a fixed-delay task, so runs don't overlap. Sale mode is handled in ScheduleServiceImpl:41-47. Tests switch it off via src/test/resources/config/application.yaml. |
| R8 failure isolation | PASS, with caveats | AlertServiceImpl:57-70 sends in afterCommit and catches RuntimeException. TelegramNotifier catches per chat. DailySummaryServiceImpl:36-42 catches. The evaluator runs inside the check transaction. A bug there would roll the check back, but it is pure code. |
| R9 mock replacement points | PASS | MockProductScraper:23, PlatformSessionManager:8-13, MockPlatformSessionManager javadoc, docs/CHECK_PIPELINE.md:98 "What must be replaced later". |
| R10 schema | PASS | schema.sql is untouched. No new entities were added, only repositories. All native-query tables and columns (alert_rule, compare_group(_item), platform_session, price_observation) exist in schema.sql. |
| R11 secrets | PASS | The example yaml has the placeholder PASTE_YOUR_BOTFATHER_TOKEN_HERE and empty chat ids. The only token-shaped strings are obvious fakes in tests and docs. config/application-local.yaml is gitignored. HttpTelegramClient:94-107 strips the token from exceptions. |
| R12 docs | PASS (spot-checked, matches code) | ALERTS.md and TELEGRAM.md match the evaluator, poller, notifier and scheduler as read. Other doc updates were not diffed line by line. |

## Findings

### Blockers
None found by reading. Tests were not run here (no Postgres), so re-run `./mvnw verify` before merge.

### Should-fix
1. AlertServiceImpl:57-70, afterCommit send. Telegram sends run on the checking thread while the DB connection is still bound (Spring releases it after afterCommit). Up to 10 s per allowed chat, serial. This also delays the HTTP response of POST /check, which TELEGRAM.md admits. Not a correctness bug. If the list of chats grows, move the send to an executor.
2. schedule/SchedulingConfig:38-43. The check run and the daily summary share one scheduler thread. A long checkAll() (slow real scraper) delays the 09:00 summary. This is harmless with the mock. Revisit when Playwright lands (a pool of 2 would do).
3. Concurrency: item_alert_state has no optimistic lock (persistence/ItemAlertStateEntity). A manual check racing a scheduled check on the same item could double-fire an alert. Low probability for a personal tool.

### Nits
- ItemCheckServiceImpl:60-63 and ItemServiceImpl:205-215. checkAll() ends with healthAll(), which the scheduler discards (CheckSchedulerImpl:56).
- BotCommandHandlerImpl:200-204. lowestSeen() loads every item's low just to pick one (acknowledged as a shortcut in a comment).
- If the target is changed after the item is at or below target, targetConditionActive is not re-evaluated until the next check. The behaviour is correct, just worth knowing.
- TelegramPollerImpl:107-125. Only RuntimeException is caught in the loop. An Error would kill the poller thread silently. This is acceptable.
- The Telegram properties record has no `enabled` field. The condition reads it from the Environment, so it is not a typed @ConfigurationProperties binding (a small deviation from the CLAUDE.md convention, and justified because the condition runs before binding).
- TelegramWiringTests uses @ActiveProfiles("local"), which needs the gitignored local yaml. This is the same as the existing tests, so a fresh clone has to create it.
- .lead/ planning files (about 750 lines) are committed to the branch. Decide whether you want them in the PR.

### Out-of-scope check
ItemController, ShortLinkResolver, ItemCheckServiceImpl and ItemServiceImpl changes are the U2b fixes: the short link that doesn't redirect returns 400, the duplicate-add race returns 409 (uq_watched_item_url_variant), and a REMOVED listing stays REMOVED until a price is found. Each has a test in ItemApiTests, so they are justified. PricePoint.from became public (used by Telegram), and WatchedItem.silencedAt was added.

### Network and platform checks
No test calls the real network (HttpTelegramClientTests uses MockRestServiceServer, the wiring test mocks TelegramClient). There are no System.out, TODO or debug leftovers. There are no hard-coded Windows or Linux paths in main code. Timezone: the summary uses properties.zone(), while the deal days use a fixed UTC+7 (documented in PriceWatcherProperties).

## Recommendation
Merge (fast-forward) after one local `./mvnw verify` with Postgres up. No blocking defects found in the code or docs. The should-fix items are future-hardening for when the real scraper arrives.
