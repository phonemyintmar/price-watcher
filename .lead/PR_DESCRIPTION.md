# Backend: price-watcher APIs, alert engine, scheduler and Telegram bot

## Summary
Spring Boot (Maven, Java 25) backend in `backend/` that serves every API used by the React frontend, stores data in Postgres (`price_watcher`, plain DDL in `backend/src/main/resources/db/schema.sql`), and adds alert rules, scheduled checks and a Telegram bot. Scraping, Playwright and login are mocked; `docs/CHECK_PIPELINE.md` lists what must be replaced.

## Units
- U1 foundation: JPA (validate), DDL schema, local profile config.
- U2/U2b items core: platform detection, short-link resolution, mock scraper, check pipeline, health, item endpoints. Fixes: a short link that doesn't redirect returns 400, a duplicate-add race returns 409, and a REMOVED listing only goes back to ACTIVE when a price is found.
- U3 deal verdicts, alert-rule endpoints, snooze/mute.
- U4 compare groups, platform sessions (mock), schedule settings.
- U5 alert engine:
  - Rules: target, all-time low, back in stock, % drop and price increase (both vs the previous price), scraper broken (no price twice in a row).
  - Each alert fires once when its condition becomes true, not on every check.
  - Alerts are sent after the check is saved, and a daily summary goes out at 09:00 Bangkok time.
  - Scheduled checks use the schedule settings, including hourly sale mode.
- U6 Telegram bot:
  - Long polling, with a `BotCommandHandler` interface and implementation.
  - Commands: /add, /show, /list, /remove, /history (text sparkline).
  - Chat-id allow-list; alerts go to every allowed chat.
  - The token is a placeholder, so polling stays off and alerts are only logged.

## Testing
- `cd backend && bash mvnw -B clean verify`: 164 tests, 0 failures. Needs JDK 25 and a local Postgres.
- An independent review passed every acceptance criterion.

## Known limitations / follow-ups
- Real Playwright scraping and login are still mocked (see docs/CHECK_PIPELINE.md).
- The frontend's URL check rejects shp.ee links before they reach the backend.
- The scrape runs inside the DB transaction; revisit this when real Playwright lands.
- The Telegram allow-list is read at startup only, and the bot ignores HTTP proxy settings.
- A target crossing while an item is snoozed is not alerted later.
- `backend/CLAUDE.md` still has Windows paths.
