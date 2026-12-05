# Check pipeline and scraping (backend)

How the backend turns a pasted link into a watched item and how each later "check" of an item updates it.
Code: `backend/.../item/` (services) and `backend/.../scrape/` (scraper + short links). Scraping is **mocked**
today; see "What must be replaced" at the end.

## From a pasted link to a page (preview and add)

`ItemServiceImpl.fetch` is shared by `POST /api/items/preview` and `POST /api/items`:

1. `ProductUrls.parse` — trim, add `https://` when there is no scheme, http(s) with a host only.
2. Short link? (`shp.ee`, `s.shopee.co.th`, `s.lazada.co.th`, `c.lazada.co.th`) → `ShortLinkResolver.resolve`.
   `HttpShortLinkResolver` follows plain HTTP redirects one hop at a time (GET, body discarded, no browser,
   5 s timeout, at most 5 hops) and stops as soon as the url leaves the short-link hosts. JS/meta-refresh
   redirects are not followed. Failure → 400 "Could not open that short link. Paste the full product link instead."
   The same 400 is returned when resolution ends **still on a short-link host** (the link answered without an
   HTTP redirect, e.g. a JS/app-link page): `s.lazada.co.th` etc. match the platform host rules, so without this
   check the short url itself would be scraped and stored as the item's `url`. The resolver returns such a url
   as-is; `fetch` is what rejects it.
3. `ProductUrls.detectPlatform` on the **resolved** url (same host rules as the frontend's `detectPlatform`;
   `shp.ee` is only accepted because it is resolved first) → else 400 unsupported.
4. `ProductUrls.canonical` — scheme + host + path, query/fragment dropped. This is the stored `url` and the
   key of the 409 duplicate rule (together with `variant`). A non-default port is kept.
5. `ProductScraper.scrape(platform, canonicalUrl, variant)`. A `ScrapeException` (page not loadable) becomes
   502 "Could not read the product page: …"; a removed listing becomes 400.

Add then validates in the frontend mock's order — Shein size (must be one of the scraped `variantOptions`),
target price (> 0, rounded to satang), duplicate url+variant (409) — saves the item and its five default alert
rules, and records the scrape result as the item's **initial check** (same code path as a later check, so the
page is visited once). The duplicate rule is a pre-check (`isWatched`); two concurrent adds (web + Telegram)
can both pass it, so the insert itself catching the `uq_watched_item_url_variant` violation is also mapped to
the same 409 "You are already watching this item." (any other integrity error still propagates as a 500).
Shein items are forced to `CLOTHING` whatever the scraper says.

## A check (`ItemCheckService`)

`check(itemId)` is one transaction per item: scrape, then `record(item, result, now)`. "Check all"
(`ItemService.checkAll`) loops over item ids calling `check` per item, so one failing item neither aborts nor
rolls back the others, then returns the health of every item. A failed check is never an HTTP error: the
endpoints return 200 with the item's health showing the problem.

| Scrape outcome | Observation row | Item changes |
|---|---|---|
| price found | price + in_stock | `ACTIVE` (also recovers REMOVED / PARSER_BROKEN; a returning REMOVED listing resets `removalDismissed`; this is the **only** way out of REMOVED), price/originalPrice/inStock, `lastSuccessAt = now`, `lastError = null`, no-price streak reset |
| page loaded, no price | `price = NULL` | `lastError = "Price element not found on page."`; streak + 1; **2 in a row → `PARSER_BROKEN`**. Last known price/stock kept. A REMOVED listing **stays REMOVED** (not ACTIVE, not PARSER_BROKEN; `removalDismissed` untouched) — the row and streak are still recorded |
| listing removed | none | `REMOVED`, `lastError = "Listing not found (404)."`, streak reset |
| `ScrapeException` | none | `lastError = exception message`; status unchanged |

`lastCheckedAt = now` in every case. The no-price streak is `item_alert_state.consecutive_no_price`; the
pipeline owns that counter (the other `item_alert_state` columns belong to the alert engine). History
(`GET .../history`) returns only rows with a price, so no-price checks never show as points. A
`ScrapeException` leaves the streak untouched, so no-price, fetch error, no-price still counts as 2 in a row
(a fetch error says nothing about the parser).

## Hook for alerts: `ItemCheckedEvent`

Every check — including the initial check on add — publishes `ItemCheckedEvent(itemId, previous, current,
item)` as a Spring application event **inside the check's transaction**:

- `previous` — the item's latest observation before this check (null if it never had one, e.g. on add);
- `current` — the observation just recorded (null for removed / not fetched; `current.price` null = no price);
- `item` — the `WatchedItem` after the check (target, mute/snooze, listing status).

The pipeline never alerts. The alert engine subscribes: a plain `@EventListener` runs in the same transaction
(state updates commit or roll back with the check); anything that sends messages should run after commit
(`@TransactionalEventListener`) so a rolled-back check never notifies. Because add also publishes, listeners
decide whether an initial check (`previous == null`) may alert. The alert engine that does this is described in
ALERTS.md.

## Mock scraper (`MockProductScraper`)

No network. Title from the url slug, base price 99–4998 THB from a hash of the url (same link = same product);
each visit moves the price a random step of at most `max-step-percent`, kept within 70–130 % of the base, and
remembered **in memory** per url+variant (reset on restart). With `out-of-stock-probability` /
`no-price-probability` (`price-watcher.mock-scraper.*`, defaults 0.03 / 0.02) a visit is sold out / finds no
price, so back-in-stock and scraper-broken paths can be exercised. Shein pages offer sizes XS–XL. It never
reports a removed listing. Tests either build it with a seeded `Random` or replace the `ProductScraper` bean
with `@MockitoBean`.

## Platform login sessions (`SessionService` + `PlatformSessionManager`)

State lives in `platform_session` (one row per platform); `session/SessionServiceImpl` owns it and the
`PlatformSessionManager` only does the browser work and reports outcomes. Login is fire-and-forget:
`POST /api/sessions/{platform}/login` commits `LOGIN_IN_PROGRESS` (+ `login_started_at`) *before* calling
`manager.startLogin(platform, listener)` and returns at once (deliberately not `@Transactional`, so the outcome can
never race an uncommitted row). The manager later calls `listener.loggedIn(accountLabel)` or `failed()` from any
thread; the service then writes `LOGGED_IN` (+ `lastVerifiedAt = now`, label if non-null) or `NOT_LOGGED_IN` in its
own transaction, but only if the row is still `LOGIN_IN_PROGRESS`. The frontend discovers the change by polling
`GET /api/sessions` every 2 s. Verify only acts on `LOGGED_IN`: `manager.isLoggedIn` true → `lastVerifiedAt = now`,
false → `EXPIRED`. A pending login cannot survive a restart (its browser is gone), so on `ApplicationReadyEvent`
every `LOGIN_IN_PROGRESS` row becomes `NOT_LOGGED_IN` (otherwise the Settings page would poll forever); the
"still in progress" guard makes a late outcome from before the reset a no-op.

`MockPlatformSessionManager` opens no browser: every login succeeds after `price-watcher.mock-session.login-delay`
(default 5 s, like the frontend mock) as "Mock {platform} account", on `CompletableFuture.delayedExecutor`
(in-memory), and `isLoggedIn` is always true.

## What must be replaced later

- **`MockProductScraper` → a real `ProductScraper`**: Playwright (headless Chromium) driving the logged-in
  browser profile of each platform, plus one parser per site (Lazada, Shopee, Shein) extracting title, image,
  shop, category, current price, "was" price, stock, and Shein size options with per-size price/stock.
  Delete the mock and its `price-watcher.mock-scraper` config when it lands.
- **Error mapping in the real scraper**: page not loadable (timeout, blocked, login wall/captcha) → throw
  `ScrapeException` with a short user-readable message; 404 / "product unavailable" page →
  `ScrapeResult.removed()`; page loaded but price not parsed → result with `price = null` (feeds PARSER_BROKEN).
- **`MockPlatformSessionManager` → a real `PlatformSessionManager`**: a Playwright *persistent* browser profile
  (user data dir) per platform, the same profile the real scraper uses. `startLogin` opens a headed window on the
  platform's login page and returns immediately; a background watcher detects the logged-in state (cookie / account
  page), reads the account name for `accountLabel`, closes the window and calls `loggedIn`, or calls `failed` on
  timeout/closed window. A second `startLogin` while a window is open should reuse it. `isLoggedIn` opens an
  account page headless and checks it is not redirected to login. Delete the mock and `price-watcher.mock-session`
  when it lands. `SessionService` and the API need no change.
- **Scraper uses the sessions**: the scraper must browse with those logged-in profiles; a session that expired
  should surface as a `ScrapeException` (and could mark the session `EXPIRED`), not as "no price", or every item
  would turn PARSER_BROKEN.
- **Scraping outside the DB transaction**: add and check currently scrape inside the transaction (marked
  `shortcut:` in `ItemServiceImpl.add` and `ItemCheckServiceImpl.check`); with multi-second browser scrapes,
  fetch first and open the transaction only to record.
- **Short links needing JavaScript**: `HttpShortLinkResolver` follows HTTP redirects only. If a share link
  lands on an app/universal-link page instead of the product, resolve it through the browser scraper instead.
- **Category**: the mock says `OTHER` (Shein `CLOTHING`); real parsers should map the site's category.
