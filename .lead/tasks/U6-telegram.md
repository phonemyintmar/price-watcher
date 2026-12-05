# U6 — Telegram bot

## Goal
A Telegram bot using long polling (getUpdates) that lets allowed chats manage the shared watchlist and receives alerts/daily summary. The real token will come later from BotFather — for now it's mocked: with a blank/placeholder token polling is disabled and the logging notifier stays active.

## Read first
- .lead/plan.md (decisions: allow-list, plain HTTP Bot API, /history text, Shein needs variant)
- .lead/tasks/U1..U5 Worker reports (config props, item service API from U2, Notifier + summary formatter from U5, telegram offset table from U1)
- backend/CLAUDE.md; docs/ files listed in plan.md

## Requirements
1. Telegram transport behind an interface (`TelegramClient` or similar: getUpdates with long-poll timeout + offset, sendMessage). Implementation via Spring's HTTP client against https://api.telegram.org/bot<token>/... No third-party Telegram library unless clearly simpler — justify if used.
2. Long-poll loop on a background thread: started only when `price-watcher.telegram.enabled` (or token present and not a placeholder); persists the update offset (table from U1) so restarts don't replay; survives network errors with backoff; stops cleanly on shutdown. Disabled in tests.
3. Command handling via a SEPARATE interface + implementation (user requirement): e.g. `BotCommandHandler` interface (`handle(chatId, text) → reply`) with an implementation (or one class per command behind a common interface + dispatcher — your call, keep it simple). Transport must not contain command logic.
4. Allow-list: only chat ids in config are served; others get no reply (or a single "not authorised" — your call, document it). Alerts/daily summary go to every allowed chat via a Telegram `Notifier` implementation that replaces the logging one when the bot is enabled.
5. Commands (reuse U2 services; ids are the same item ids the web uses — if ids are long UUIDs, consider whether a short display id is needed and decide; document):
   - `/add <url> [target]` — resolve short links (shp.ee, s.lazada.co.th) via U2's ShortLinkResolver, detect platform, save the item (same validation as POST /api/items; Shein requires a variant, e.g. `/add <url> [target] [size=M]` — design it and show usage on error), reply with id, title, current price.
   - `/show <id>` — details + current price, lowest seen, target, stock, health.
   - `/list` — each item: current price, lowest seen, target.
   - `/remove <id>`
   - `/history <id>` — recent prices as text (dates in Asia/Bangkok, THB) plus a simple text sparkline; no image.
   - `/start` and `/help` — usage. Unknown command → usage.
   - Friendly errors for bad args / unknown id / validation failures (reuse the API error messages).
6. Tests: command handler unit tests for every command incl. error paths (mock services + resolver); transport tested with a fake client (no network); allow-list; notifier fan-out. `./mvnw clean verify` green on JDK 25.
7. Config: token + allowed chat ids in the local profile (placeholder values), documented how to set the real token.

## Finish with
After implementing and verifying, run the /document-changes skill (docs: bot setup, commands, allow-list, how to plug in the real token). Then append your detailed report to this file.

---
## Worker report
