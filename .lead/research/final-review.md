# Final review (independent)
Verdict: PASS, no must-fix defects found.

## Criteria
- API coverage: all 26 routes in docs/API.md / frontend HttpPriceWatcherApi.ts have a controller mapping (items, compare-groups, deals, health, sessions, schedule, alert-rules). PASS.
- DDL / Postgres: backend/src/main/resources/db/schema.sql, no Flyway/Liquibase; docs/DATABASE.md. PASS (not re-run).
- Mocked scraping/login/session: MockPlatformSessionManager, mock scraper; docs/CHECK_PIPELINE.md lists replacements. PASS.
- Telegram: TelegramPoller/Impl (getUpdates long poll, offset persisted, backoff), BotCommandHandler interface + Impl (/add /show /list /remove /history, plus /start /help), allow-list in TelegramPollerImpl.handle; token gate TelegramBotCondition. PASS.
- Alert rules: alert/AlertEvaluator.java:60-85 transitions (target crossing + re-arm, strict new ATL in-stock, back-in-stock via lastInStock, PERCENT_DROP/PRICE_INCREASE vs last priced price, SCRAPER_BROKEN once per streak, bypasses silence). Sent after commit (AlertServiceImpl). Daily summary present. PASS.
- Scheduler: CheckSchedulerImpl/ScheduleServiceImpl. PASS.
- Tests: 164 per lead; evaluator, service, text, bot handler, poller, API tests exist. PASS.
- Secrets: backend/config/application-local.yaml is gitignored (not tracked); example holds placeholder; application.yaml token "". PASS.
- Out-of-scope: no diff under frontend/, CLAUDE.md, pom (pom diff empty per stat filter). No System.out/TODO/FIXME in backend/src. PASS.
- Docs: ALERTS, TELEGRAM, CHECK_PIPELINE, API etc. consistent with code on spot-checks. PASS (not exhaustively verified).

## Minor notes (not blockers)
1. AlertEvaluator: a snoozed/muted item advances state, so a target crossing during a snooze is never alerted (documented design).
2. targetConditionActive is not recomputed when target is edited via PATCH; takes effect at next check (acceptable).
3. BotCommandHandlerImpl.lowestSeen() loads all items' lows to pick one (marked shortcut, fine for personal list).
4. "Lowest seen" is in-stock-only (findLowestInStockPerItem), so /show may differ from a sold-out lower price; consistent with ATL rule.
5. Allow-list read at startup only; empty list + enabled bot only warns.
6. Scrape runs inside the check transaction (marked shortcut) - revisit with the real Playwright scraper.
7. Delete of local backend/config/application-local.yaml exists on disk only (ignored); fine.
