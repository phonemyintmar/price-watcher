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

**Status: DONE** (2026-12-05). Not committed. `cd backend && JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 bash mvnw -B clean verify`
→ BUILD SUCCESS, **164 tests** (was 136, +28), 0 failures/errors/skips. **No schema change** (U1's `telegram_state`
singleton holds the offset). Dev DB after tests: `watched_item` 0 rows, `telegram_state.last_update_id` 0.

### Files (backend/src/main/java/com/pm/price_watcher/)
- New `telegram/TelegramBotCondition` (+ nested `Off`): bot on iff `price-watcher.telegram.enabled` (default true)
  AND token matches BotFather shape `\d+:[A-Za-z0-9_-]{30,}` → blank and placeholder tokens both mean off.
- New `telegram/TelegramClient` (interface; `getUpdates(offset, timeout)`, `sendMessage(chatId, text)`, record `Update`),
  `TelegramException`, `HttpTelegramClient` (Spring `RestClient` + JDK HttpClient, POST JSON to
  api.telegram.org/bot<token>/…; separate poll (45s) / send (10s) read timeouts; splits >4096-char texts at line
  breaks; rewraps all failures without the url so the token never reaches logs). No third-party library.
- New `telegram/BotCommandHandler` (interface `String handle(String text)`) + `BotCommandHandlerImpl`: /start, /help,
  /list, /show, /add, /history, /remove, unknown → usage. All via `ItemService` (add = same validation/short-link
  resolution/409 as POST /api/items); ApiException messages reused verbatim; BadRequest from /add gets usage appended.
  chatId isn't passed: one shared watchlist, so it's unused (YAGNI).
- New `telegram/TelegramPoller` (interface `pollOnce()`) + `TelegramPollerImpl` (`SmartLifecycle`, daemon thread
  `telegram-poller`, backoff 1s→5min, stop interrupts + joins 5s). Offset saved **before** handling each update
  (no replay of commands after a crash; may lose that reply). Non-allowed chats: no reply, chat id logged at INFO
  (this is how the user discovers ids). Empty allow-list → WARN at start.
- New `telegram/TelegramNotifier` (`Notifier`, per-chat failure isolation).
- `alert/LoggingNotifier`: condition now `@Conditional(TelegramBotCondition.Off.class)` (was token-blank SpEL).
- `alert/DailySummary`: private `label` → public `healthLabel` (reused by /show).
- `src/main/resources/application.yaml`: + `telegram.enabled: true`, comments. `src/test/resources/config/application.yaml`:
  + `telegram.enabled: false` (tests never poll/send even with a real token in the local profile).
- `backend/config/application-local.example.yaml` (+ gitignored local copy): token placeholder
  `PASTE_YOUR_BOTFATHER_TOKEN_HERE`, empty allow-list, comments on how to find chat ids.

### Decisions
- Ids: existing numeric DB ids are short → no display id; `12` and `#12` accepted.
- /add syntax: `/add <url> [target] [size=<size>]`; target accepts `1290`, `1,290.50`, `฿1290`.
- /history: last 20 priced points, oldest first, Bangkok times, sparkline `▁…█` (flat ▄ when equal), low/high.
- /show lowest-seen uses `listWithLowestSeen()` filtered (marked `shortcut:`).

### Tests (new, 28)
- `telegram/BotCommandHandlerTests` (14; SpringBootTest + real ItemService/DB, scraper & resolver mocked, rollback):
  bot off in tests (LoggingNotifier, no poller/client beans); help/start/unknown/plain text/`@bot` suffix; /add happy
  with target, short-link resolution, Shein size required/invalid/ok, errors (no args, unsupported/bad url, bad
  target, 0 target, too many args, short-link failure, duplicate); /list empty + exact text; /show full details incl.
  muted+notes; /show,/history,/remove: missing, non-numeric, extra, negative, unknown id; /remove; /history exact
  text + empty + 20-point cap; sparkline; generic reply on unexpected exception.
- `telegram/TelegramPollerTests` (5; fake client, real telegram_state restored): allow-list (stranger ignored), non-text
  skipped, offset persisted and next poll uses +1, stored offset skips old updates on restart, handler throw + reply
  failure don't stop the round, getUpdates failure keeps offset, background loop survives errors/backoff and stops.
- `telegram/HttpTelegramClientTests` (4; MockRestServiceServer): request/response JSON, chunking, errors without token.
- `telegram/TelegramNotifierTests` (2): fan-out with one failing chat; empty list.
- `telegram/TelegramBotConditionTests` (2): token shapes; condition matrix (blank/placeholder/real/real+disabled).
- `telegram/TelegramWiringTests` (1; real-looking token, mocked TelegramClient, @DirtiesContext): TelegramNotifier
  replaces LoggingNotifier, poller running, notifier sends to both chats.
- Smoke: app starts cleanly with the placeholder token (`GET /api/items` 200, no Telegram log lines). With a fake
  real-shaped token: polling started, backoff 1/2/4/8s on IOException, token absent from log, clean shutdown.
  (This smoke caught a missing `@Autowired` on the two-constructor beans — fixed; now covered by TelegramWiringTests.)

### Docs (/document-changes ran)
- New `docs/TELEGRAM.md`: how to plug in the BotFather token + discover/allow chat ids, on/off condition, allow-list
  behaviour, classes, token-leak rule, poll loop/offset/backoff, command reference + error texts, test switch, smoke.
- `docs/OVERVIEW.md` (status + map entry), `docs/BACKEND.md` (layout line, `telegram.enabled` row, token row),
  `docs/ALERTS.md` (stale Notifier-condition section updated).

### Notes / concerns
- Polling through an HTTP proxy isn't configured (JDK HttpClient uses no proxy by default); fine for a direct
  connection, add `.proxy(ProxySelector.getDefault())` if deployed behind one.
- Setting `telegram.enabled` in the local profile would override the test switch (documented).
- Allow-list changes need a restart.
