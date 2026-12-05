# Telegram bot

Code: `backend/.../telegram/`. The bot is a second front end to the **same** watchlist as the web app (same items,
same numeric ids, same `ItemService` validation and error texts). It also delivers alerts and the daily summary
(ALERTS.md) by implementing `alert.Notifier`.

## Turning it on (real BotFather token)

The bot runs only when **both** hold (`TelegramBotCondition`):

- `price-watcher.telegram.enabled` is true (default in `application.yaml`), and
- `price-watcher.telegram.token` looks like a real BotFather token: `<digits>:<30+ chars of [A-Za-z0-9_-]>`.

Blank or a placeholder (the example file ships `PASTE_YOUR_BOTFATHER_TOKEN_HERE`) ⇒ no Telegram beans at all: no
polling thread, no network calls, and `LoggingNotifier` writes alerts to the log instead. `TelegramBotCondition.Off`
is the exact inverse, so exactly one `Notifier` bean exists.

Steps:

1. In Telegram, talk to @BotFather → `/newbot` → copy the token.
2. Put it in `backend/config/application-local.yaml` (gitignored; never in `application.yaml` or the example file):
   ```yaml
   price-watcher:
     telegram:
       token: "123456789:AA...your token..."
       allowed-chat-ids: []
   ```
3. Start the app (local profile, see BACKEND.md), then send `/start` to the bot from every chat that should use it.
   Not-yet-allowed chats get **no reply**, but the log shows
   `Ignoring a message from chat 123456789: not in price-watcher.telegram.allowed-chat-ids`.
4. Copy those ids into `allowed-chat-ids` (e.g. `[123456789, -1001234567890]`; group ids are negative) and restart.
   The allow-list is read at startup only.

If the bot account has a webhook set, getUpdates fails with HTTP 409 (logged by the poll loop); delete the webhook
(`https://api.telegram.org/bot<token>/deleteWebhook`).

## Allow-list

`allowed-chat-ids` is the only access control. Allowed chats can run every command against the shared watchlist; any
other chat's messages are dropped silently (no reply, so the bot doesn't reveal itself) and their chat id logged at
INFO. Alerts and the daily summary go to every allowed chat. An enabled bot with an empty list logs a WARN at start
and serves nobody.

## Pieces

| Class | Role |
|---|---|
| `TelegramClient` / `HttpTelegramClient` | Transport only: `getUpdates(offset, timeout)` and `sendMessage(chatId, text)` via Spring `RestClient` (JDK HttpClient) on `https://api.telegram.org/bot<token>/…`, JSON bodies, plain text (no parse mode, so titles need no escaping). No third-party Telegram library. |
| `BotCommandHandler` / `BotCommandHandlerImpl` | All command logic (user requirement: separate from transport). `handle(text) → reply`; never throws. |
| `TelegramPoller` / `TelegramPollerImpl` | Long-poll loop + allow-list + offset persistence; `SmartLifecycle`. |
| `TelegramNotifier` | `Notifier` for alerts / daily summary: one `sendMessage` per allowed chat. |
| `TelegramBotCondition` (+ `.Off`) | On/off switch described above. |

Transport details that matter:

- Two `RestClient`s: getUpdates read timeout = poll wait (30 s) + 15 s; sendMessage 10 s, because alerts are sent
  synchronously on the checking thread (after commit).
- Texts over 4096 chars (Telegram's limit, e.g. a long `/list`) are split at line breaks into several messages.
- The token is part of every request url, and `RestClient` exception messages include the url. `HttpTelegramClient`
  therefore rewraps every failure as `TelegramException` with only the method, HTTP status + Telegram's error body, or
  the root exception class name — never the original message. Keep it that way when touching error handling.

## Polling loop and offset

- Runs on the daemon thread `telegram-poller`, started/stopped by the context (`SmartLifecycle`; `stop()` interrupts
  the long poll and joins up to 5 s, before the datasource closes).
- Each round: read `telegram_state.last_update_id` (singleton row from schema.sql), `getUpdates(offset = last + 1,
  timeout 30 s, allowed_updates = ["message"])`. Asking with an offset also tells Telegram to drop older updates.
- Per update: the offset is **saved before** the message is handled. So a crash never replays a command (no double
  `/add`), at the cost of possibly losing that one reply. Updates with id ≤ stored offset are skipped. Non-text
  messages and non-message updates just advance the offset.
- A command that throws gets `Something went wrong. Please try again later.`; a failed reply is logged and the round
  continues with the next update.
- A failed getUpdates (network, 409 webhook, 401 bad token) backs off 1 s, 2 s, 4 s … capped at 5 min, reset after
  the next successful round. The offset is untouched.

## Commands

Ids are the item numbers shown as `#12`; `12` and `#12` both work. Commands are case-insensitive and the group-chat
form `/list@YourBot` is accepted.

| Command | Reply |
|---|---|
| `/start`, `/help` | Command list. Unknown commands and plain text get "Unknown command." + the list. |
| `/list` | Count, then per item `DailySummary.itemLines` (same text as the daily summary): name, `now ฿x (sold out) · lowest ฿y · target ฿z`, and a "Needs attention" line when health says so. |
| `/show <id>` | Name, price (+ "was" price) and stock, lowest seen (in-stock ATL with date), target, health label + reasons, last checked, muted/snoozed, notes, url. |
| `/add <url> [target] [size=<size>]` | `ItemService.add` — so short links (shp.ee, s.lazada.co.th) are resolved, the platform detected, duplicates (409) and targets validated exactly as `POST /api/items`. `target` accepts `1290`, `1,290.50`, `฿1290`. Shein needs `size=` (one of the sizes the page offers); without it the reply is the API's `Pick a size: XS, S, M…` plus usage. Replies with the new id, name and price. |
| `/history <id>` | Last 20 priced points (oldest first, times in `price-watcher.zone`, "sold out" marked), a `▁▂▃▄▅▆▇█` sparkline scaled between their low and high (flat line when all equal), and low/high. No image chart. |
| `/remove <id>` | Deletes the item (same cascade as the API). |

Errors: missing/extra/non-numeric id → `Usage: /show <id> …`; unknown id → the API's `Item 12 not found.`; any
`BadRequestException` from `/add` → the API message + `/add` usage; other `ApiException`s (409 duplicate, 502 page
unreadable) → the API message alone.

## Tests

- `src/test/resources/config/application.yaml` sets `price-watcher.telegram.enabled: false`, so even a real token
  in the local profile never polls or messages Telegram during tests (`LoggingNotifier` is the bean). Don't set
  `enabled` in the local profile — profile files override that test switch.
- `BotCommandHandlerTests`: every command through the real `ItemService` + DB (scraper and short-link resolver
  mocked, rolled back). `TelegramPollerTests`: fake client (`FakeTelegramClient`), real `telegram_state` row
  (restored after each test). `HttpTelegramClientTests`: wire format against `MockRestServiceServer`.
  `TelegramWiringTests`: real-looking token + mocked `TelegramClient` → bot beans replace the logging notifier
  (`@DirtiesContext` so its poller thread stops).
- Manual smoke without a real bot: start with
  `-Dspring-boot.run.arguments="--price-watcher.telegram.token=123456789:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"` —
  polling starts, fails (401 or no network) and backs off; the token must not appear in the log.
