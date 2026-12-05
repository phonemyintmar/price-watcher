# Price Watcher API contract (frontend -> Spring Boot backend)

Sources (all under `frontend/`): `docs/API.md` (repo root docs), `src/api/endpoints.ts` (paths, truth), `src/api/PriceWatcherApi.ts` (abstract contract + UrlPreview/NewItemInput/ItemUpdate/CompareGroupInput), `src/api/HttpPriceWatcherApi.ts` (real client), `src/domain/types.ts` (DTOs), `src/api/mock/MockPriceWatcherApi.ts` (reference behaviour + validation), `src/domain/*.ts` (rules), `docs/DOMAIN_RULES.md`.
Result: docs/API.md, endpoints.ts and HttpPriceWatcherApi.ts agree exactly (28 endpoints). No path/method disagreements found.

## 1. Wire conventions

- Base path `/api`. JSON in/out. Request headers: `Accept: application/json`; `Content-Type: application/json` only when a body is sent. Bodiless POSTs (mute, unmute, check, keep, login, verify, check-all) send NO body.
- Enum values: UPPER_CASE Java enum names (no lowercase variants anywhere). Alert-rule discriminator is `kind` (not `type`).
- Timestamps: ISO-8601 instant strings (Java `Instant`, e.g. `2026-12-05T10:15:30Z` or with millis/offset; client uses `Date.parse`, so any ISO with offset works). Never epoch numbers. Serialize `Instant` as string (disable WRITE_DATES_AS_TIMESTAMPS).
- Money: plain JSON numbers in baht (THB), NOT satang. Decimals allowed (formatter shows up to 2 fraction digits; mock uses integers). Use `BigDecimal`/double serialised as JSON number (not string). Compare is by `===` for ties (cheapest.itemIds) so keep exact decimal values stable.
- Percent fields (`percentVsMedian`, `advertisedDiscountPercent`) are numbers rounded to 1 decimal.
- IDs: opaque strings (mock uses `item-1`, `group-1`; counter prefix). Backend may use any string form (e.g. numeric id serialised as string, or UUID) but MUST be JSON strings; client URL-encodes ids in paths. Compare group `itemIds` are strings.
- Nullability: nullable fields are always present as `null` (not omitted). Return all fields.
- 204 No Content (empty body) for the two DELETEs. Everything else returns 200 + JSON (201 for POST create would also be accepted since client uses `res.ok`, but docs say simply "returns X").
- Errors: any non-2xx with JSON body `{ "detail": "..." }` (Spring ProblemDetail) or `{ "message": "..." }`; `detail` is preferred, else `message`, else raw text, else "status statusText". The string is shown verbatim to the user, so write plain-English messages. Status meaning: 400 invalid input, 404 unknown id, 409 conflict (duplicate item, keep on non-removed listing). Network failure -> client status 0 (not server-relevant).
- CORS: not needed locally (Vite proxies `/api` to backend). `VITE_API_BASE_URL` can point cross-origin in prod, in which case CORS would be required (docs say nothing; open question).

## 2. Mock vs real switch

- `src/api/createApi.ts`: `VITE_API_MODE` = `mock` (default when empty/unset) | `http`; any other value throws at startup. Only place that reads it.
- http mode: `new HttpPriceWatcherApi(VITE_API_BASE_URL ?? '')` (trailing slashes stripped); empty = same origin. Requests are `baseUrl + '/api/...'`.
- Vite dev proxy (`vite.config.ts`): `'/api'` -> `API_PROXY_TARGET` (default `http://localhost:8080`), `changeOrigin: true`. `API_PROXY_TARGET` has no VITE_ prefix (dev server only). Env documented in `frontend/.env.example`; typings in `src/env.d.ts`. So backend: port 8080, context path root, controllers under `/api`.

## 3. Enums (literal values)

| Enum | Values |
|---|---|
| Platform | `LAZADA`, `SHOPEE`, `SHEIN` (also the `{platform}` path segment in sessions endpoints, uppercase) |
| ItemCategory | `CLOTHING`, `ELECTRONICS`, `HOME`, `BEAUTY`, `OTHER` (Shein items always CLOTHING) |
| ListingStatus | `ACTIVE`, `REMOVED`, `PARSER_BROKEN` |
| AlertRule.kind | `AT_OR_BELOW_TARGET`, `PERCENT_DROP`, `ALL_TIME_LOW`, `BACK_IN_STOCK`, `PRICE_INCREASE` |
| DealVerdict | `REAL_DEAL`, `NORMAL`, `PRICIER_THAN_USUAL`, `FAKE_DISCOUNT`, `INSUFFICIENT_DATA` |
| HealthStatus | `OK`, `STALE`, `PARSER_BROKEN`, `DEAD_LISTING` |
| SessionStatus | `LOGGED_IN`, `EXPIRED`, `NOT_LOGGED_IN`, `LOGIN_IN_PROGRESS` |

## 4. DTOs (types.ts:14-132, PriceWatcherApi.ts:15-52)

WatchedItem (every field always present):
```
id: string
platform: Platform
url: string                      // canonical URL
title: string
imageUrl: string|null
shop: string|null
category: ItemCategory
variant: string|null             // Shein size; required for Shein, normally null elsewhere
currentPrice: number|null        // null until first successful check
originalPrice: number|null       // advertised "was" price
targetPrice: number|null
inStock: boolean
listingStatus: ListingStatus
removalDismissed: boolean
notes: string                    // never null; "" when none
lastCheckedAt: string|null
lastSuccessAt: string|null
lastError: string|null
snoozedUntil: string|null        // may be in the past (expired); client ignores expired
muted: boolean
createdAt: string
```
PricePoint `{timestamp: string, price: number, inStock: boolean}`; PriceLow `{price: number, timestamp: string}`.

AlertRule (discriminated by `kind`; `enabled` boolean required on all; `percent` only on PERCENT_DROP):
```
{kind:"AT_OR_BELOW_TARGET", enabled}
{kind:"PERCENT_DROP", enabled, percent}      // percent number 1..90 inclusive
{kind:"ALL_TIME_LOW", enabled}
{kind:"BACK_IN_STOCK", enabled}
{kind:"PRICE_INCREASE", enabled}
```
Non-PERCENT_DROP rules carry no `percent` key. Duplicates of a kind are allowed. List order is preserved as saved.

DealAssessment:
```
itemId: string
verdict: DealVerdict
currentPrice: number|null
median30d: number|null
low30d: PriceLow|null
allTimeLow: PriceLow|null
percentVsMedian: number|null     // signed %, 1 decimal; negative = cheaper
advertisedDiscountPercent: number|null   // 1 decimal; only when originalPrice > currentPrice
explanation: string              // always non-null
```
CompareGroupView `{id, name, itemIds: string[], cheapest: {price: number, itemIds: string[]}|null}`.
ItemHealth `{item: WatchedItem (full), status: HealthStatus, reasons: string[]}`.
PlatformSession `{platform, status: SessionStatus, lastVerifiedAt: string|null, accountLabel: string|null}`.
ScheduleSettings `{intervalHours: number, jitterSecondsMin: int, jitterSecondsMax: int, saleMode: boolean, saleModeUntil: string|null}`.
UrlPreview `{url (canonical, short links resolved), platform, title, imageUrl|null, shop|null, category, currentPrice|null, originalPrice|null, inStock: boolean, variantOptions: string[], variantRequired: boolean}`.

## 5. Endpoints (28)

Resource groups: items (CRUD + preview, history, deal, health, alert-rules, snooze/mute/unmute, check, keep), compare-groups, deals, health, sessions, settings/schedule.

| # | Method Path | Request | Response | Notes / errors |
|---|---|---|---|---|
| 1 | GET /api/items | - | WatchedItem[] | order unspecified (mock: insertion) |
| 2 | POST /api/items | `{url: string, variant?: string\|null, targetPrice?: number\|null, notes?: string}` | WatchedItem | 400: unsupported URL (platform not detected), Shein without valid variant (must be in preview.variantOptions; msg "Pick a size: XS, S, ..."), targetPrice not finite or <= 0. 409: same canonical url + same variant already watched ("You are already watching this item."). Variant trimmed, blank->null. notes default "". On success: ACTIVE, currentPrice/originalPrice/shop/etc. from the fetch, lastCheckedAt=lastSuccessAt=createdAt=now, lastError null, muted false, removalDismissed false, writes first price point, and seeds default alert rules (below). Client sends `url` = preview.url (canonical). |
| 3 | POST /api/items/preview | `{url}` | UrlPreview | 400 "Only Lazada, Shopee and Shein Thailand product links are supported." Triggers a live fetch/scrape (no persistence). |
| 4 | POST /api/items/check | none | ItemHealth[] | "Check all now": fetch every item, return refreshed health for all. Synchronous from client view. |
| 5 | GET /api/items/{id} | | WatchedItem | 404 |
| 6 | PATCH /api/items/{id} | `{targetPrice?: number\|null, notes?: string}` | WatchedItem | Partial update: key absent = unchanged; `targetPrice: null` = clear target; positive number sets; <=0 or non-finite -> 400 "Target price must be a positive amount in baht." Need to distinguish absent vs explicit null (Jackson JsonNullable/Map/JsonNode). 404. |
| 7 | DELETE /api/items/{id} | | 204 | Also deletes history, alert rules, and removes id from every compare group. 404 if unknown. |
| 8 | GET /api/items/{id}/history?from=&to= | query `from`,`to` optional ISO instants (client sends `from` as `new Date().toISOString()` e.g. `2026-11-01T00:00:00.000Z`, URL-encoded; `to` never sent in UI) | PricePoint[] | Inclusive both ends (`from <= t <= to`). Return ascending by timestamp (mock stores chronological; chart assumes it). Includes out-of-stock points. 404 if item unknown. Empty array if none. UI ranges: 30/90/(maybe all=no from). |
| 9 | GET /api/items/{id}/deal | | DealAssessment | rules in section 6. 404. |
| 10 | GET /api/items/{id}/health | | ItemHealth | must classify identically to #22. 404. Item detail page loads item through this endpoint (uses `data.item` + `data.status`). |
| 11 | GET /api/items/{id}/alert-rules | | AlertRule[] | 404. Items with none stored -> `[]`. |
| 12 | PUT /api/items/{id}/alert-rules | AlertRule[] (bare JSON array body, not wrapped) | AlertRule[] | Replaces whole list. 400: body not an array; unknown `kind` ("Unknown alert rule kind: X."); `enabled` not boolean ("Alert rule K needs enabled true/false."); PERCENT_DROP percent missing/non-number/outside 1..90 ("Percent drop must be between 1% and 90%."). 404. |
| 13 | POST /api/items/{id}/snooze | `{days: int}` | WatchedItem | 1..365 whole days else 400 "Snooze for 1 to 365 whole days."; sets `snoozedUntil = now + days*24h`. 404. |
| 14 | POST /api/items/{id}/mute | none | WatchedItem | `muted=true`. |
| 15 | POST /api/items/{id}/unmute | none | WatchedItem | `muted=false` AND `snoozedUntil=null`. |
| 16 | POST /api/items/{id}/check | none | ItemHealth | "Check now": real fetch of one item; return its health after. Sets lastCheckedAt. Success: lastSuccessAt=now, lastError=null, update price/stock, append PricePoint. Failure: set lastError (REMOVED -> "Listing not found (404)."; PARSER_BROKEN -> "Price element not found on page."), keep lastSuccessAt. Note mock never errors with 5xx; backend should still return 200 ItemHealth reflecting failure rather than 5xx where possible. |
| 17 | POST /api/items/{id}/keep | none | WatchedItem | sets `removalDismissed=true`. 409 "Only removed listings can be kept." if listingStatus != REMOVED. 404. |
| 18 | GET /api/compare-groups | | CompareGroupView[] | |
| 19 | POST /api/compare-groups | `{name: string, itemIds: string[]}` | CompareGroupView | 400: blank name ("Give the compare group a name."), name trimmed; itemIds de-duplicated; <2 distinct items ("A compare group needs at least 2 different items."); group has a SHEIN item and any non-CLOTHING item ("Shein items can only be compared with other clothing items."). Unknown item id: mock throws 404 "Item X not found." (while building the list). |
| 20 | PUT /api/compare-groups/{id} | same | CompareGroupView | same validation; 404 unknown group. Link/unlink = send full new itemIds. |
| 21 | DELETE /api/compare-groups/{id} | | 204 | 404 unknown. |
| 22 | GET /api/health | | ItemHealth[] | all items, including OK ones (client filters; nav badge counts via needsAttention client-side). |
| 23 | GET /api/deals | | DealAssessment[] | exactly one per watched item, matched client-side by `itemId`; order irrelevant. |
| 24 | GET /api/sessions | | PlatformSession[] | One entry for each of LAZADA, SHOPEE, SHEIN (always all 3). Polled every 2 s while any is LOGIN_IN_PROGRESS, so must itself transition to LOGGED_IN (or EXPIRED/NOT_LOGGED_IN on failure). |
| 25 | POST /api/sessions/{platform}/login | none | PlatformSession | Starts backend-driven browser login; return status `LOGIN_IN_PROGRESS` immediately (do not block until user finishes). Unknown platform: 404 (mock) "Unknown platform X." (Spring enum path conversion would give 400 by default; either shown as error). |
| 26 | POST /api/sessions/{platform}/verify | none | PlatformSession | Verify session still valid; if LOGGED_IN set lastVerifiedAt=now. Returns current session (if still LOGIN_IN_PROGRESS it just reports that). |
| 27 | GET /api/settings/schedule | | ScheduleSettings | singleton; default `{intervalHours:5, jitterSecondsMin:30, jitterSecondsMax:300, saleMode:false, saleModeUntil:null}` (seed.ts:134) |
| 28 | PUT /api/settings/schedule | ScheduleSettings | ScheduleSettings | 400 with exact messages: "Interval must be between 4 and 6 hours." (intervalHours finite, 4..6 inclusive; may be fractional); "Jitter 'from' and 'to' must be whole seconds."; "Jitter 'from' can't be negative."; "Jitter 'from' must be less than or equal to 'to'."; "Jitter 'to' can be at most 900 seconds."; "Sale mode end date is not a valid date." (form shows message verbatim). Check order as listed. |


## 6. Server-side computations the backend MUST do (frontend does NOT recompute)

Frontend recomputes nothing for deal/health on real data; it only filters/sorts display. Backend must reproduce `docs/DOMAIN_RULES.md` and the `src/domain/*` functions exactly:

Deal (`pricing.ts`): window 30 days (`t > now-30d && t <= now`), in-stock points only. Daily closes: last point per Bangkok calendar day (UTC+7, day = floor((t+7h)/24h)); ties on time -> later one. `median30d` = median of daily closes (even count -> mean of two middle). `low30d`/`allTimeLow` = lowest in-stock price (all-time over all history, 30d over window); tie -> most recent timestamp. `days` = number of distinct daily closes. `percentVsMedian = round1((price-median)/median*100)` (null if price null or median null/0). `advertisedDiscountPercent = round1((orig-price)/orig*100)` only if price and original non-null and original > price. Verdict order: (1) price null -> INSUFFICIENT_DATA, explanation "No price has been fetched yet."; (2) median null or days < 7 -> INSUFFICIENT_DATA, "Only {days} day(s) of price history in the last 30 days; need 7 to judge."; (3) percentVsMedian <= -10 -> REAL_DEAL "฿X is N% below the 30-day median of ฿M."; (4) advertised >= 30 and percentVsMedian > -5 -> FAKE_DISCOUNT "Claims P% off ฿O, but ฿X is {N% above | about the same as} the usual 30-day median of ฿M." ("N% above" only when percentVsMedian>0 and rounded diff>0); (5) percentVsMedian > 10 -> PRICIER_THAN_USUAL "฿X is N% above the 30-day median of ฿M."; (6) NORMAL "฿X is close to the 30-day median of ฿M." N = abs(round(percentVsMedian)); P = round(advertised). Money text: `฿` + en-US grouping, max 2 fraction digits (e.g. ฿1,290, ฿89.5). Note: low30d/allTimeLow/median still returned in INSUFFICIENT_DATA cases.

Health (`health.ts`): ageMs = now - (lastSuccessAt ?? createdAt); STALE if ageMs > 2 * schedule.intervalHours hours (normal interval only, never sale mode). reasons: stale: lastSuccessAt ? "Last successful check was {floor(hours)}h ago (expected every {intervalHours}h)." : "Never checked successfully since it was added {h}h ago."; plus "Last error: {lastError}" when lastError and listingStatus ACTIVE. PARSER_BROKEN listing -> status PARSER_BROKEN, reason prepended: "Page could not be read: {lastError}" or "Page could not be read." REMOVED -> DEAD_LISTING, prepended: "Listing was removed or is no longer available." + (price!=null ? " Last known price ฿X." : ""). Worst wins DEAD_LISTING > PARSER_BROKEN > STALE > OK; reasons worst first (REMOVED reason unshifted last so it is first).

Client-side only (not server): `needsAttention` (status != OK except DEAD_LISTING with removalDismissed) for the nav badge; watchlist filter/search/sort (platform, text on title+shop+variant, sort by target gap / percentVsMedian / lastCheckedAt); activeSnooze (ignore past snoozedUntil); formatting; default target suggestion; platform URL pre-validation (`detectPlatform`); day-range `from` calc for history.

Compare cheapest (`compare.ts`): only items with price != null, inStock, listingStatus ACTIVE; min price; ties list every id (in group order); none -> null. Must be recomputed on every GET (derived).

Platform detection (server must do on preview/add): host (lowercased, strip `www.`) equals or ends with `.lazada.co.th` / `.shopee.co.th`; SHEIN only `th.shein.com`, `m.shein.com`; http/https only; scheme-less input accepted (prepend https://); lookalikes rejected. Canonical url in mock = origin + pathname (query dropped).

Default alert rules for a new item (order): AT_OR_BELOW_TARGET enabled; PERCENT_DROP disabled percent 10; ALL_TIME_LOW enabled; BACK_IN_STOCK enabled; PRICE_INCREASE disabled.

## 7. Fetch/scrape-triggering endpoints

- `POST /api/items/preview` `{url}`: scrape page, return UrlPreview (no save). Used by Add dialog; if `variantRequired` the user must pick one of `variantOptions` (Shein). Dialog suggests target = round(currentPrice * (1 - SUGGESTED_TARGET_DISCOUNT)) client-side.
- `POST /api/items`: validate again (re-fetch), save, return WatchedItem with first price.
- `POST /api/items/{id}/check`, `POST /api/items/check`: manual scrape; return ItemHealth (full item inside) — page updates from returned item; then calls health-changed to refresh nav.
- `POST /api/sessions/{platform}/login`: backend opens its own browser profile for user to log in; returns immediately with `LOGIN_IN_PROGRESS`; completion discovered by client polling `GET /api/sessions` every 2 s while any status is LOGIN_IN_PROGRESS (no push). `POST .../verify` checks the session and refreshes `lastVerifiedAt`; `accountLabel` shows which account (nullable). Mock auto-completes after 5 s.
- Scheduled checking itself is backend-internal (uses ScheduleSettings: intervalHours, jitter random delay between jitterSecondsMin..Max, saleMode = hourly, until saleModeUntil, after which sale mode switches itself off).
- `saleModeUntil` from UI = end of chosen day in the browser's time zone (23:59:59 local as ISO instant), and `null` whenever saleMode is false (ScheduleForm.tsx:24,46). Server should store as-is.

## 8. docs vs code disagreements / notes

- None on paths, methods, bodies or types. Minor documentation gaps:
  - API.md says unmute "WatchedItem (clears mute and snooze)"; endpoints.ts comment table omits that; consistent in behaviour.
  - API.md: 409 covers "duplicate item, keeping a listing that is not removed" - matches mock.
  - API.md does not document the 404 for unknown `{platform}` or that unknown item id in a compare-group body yields 404 (not 400) in the mock; both are implementation choices.
  - Docs say prices "plain numbers in baht"; seeds are integers but frontend handles decimals.
  - No doc of history ordering (assume ascending) or of `to` param (supported but UI never sends).
  - `endpoints.ts` comment says `PATCH` ItemUpdate fields optional; absent vs null semantic only visible in mock code (`!== undefined`).

## 9. Existing frontend tests pinning API behaviour

- `frontend/src/api/HttpPriceWatcherApi.test.ts`: path+body for snooze (`POST /api/items/a%2Fb/snooze` body `{"days":3}`; base URL trailing slash stripped); `/api/deals` GET and `/api/items/item-1/health` GET; history query `?from=2026-11-01T00%3A00%3A00Z`; 204 -> undefined; Spring `{detail}` -> ApiError(400,msg); network failure -> status 0.
- `frontend/src/api/mock/MockPriceWatcherApi.test.ts`: behavioural spec for validation (400/409), cheapest ties/out-of-stock, snooze/mute/unmute, keep (removed only), check, sessions login, schedule limits, delete unlinks groups. Good to port as backend integration tests.
- `frontend/src/api/hooks.test.tsx`, `src/App.test.tsx` (uses both HttpPriceWatcherApi and Mock), `src/domain/{pricing,health,compare,platform,rules}.test.ts` (rule thresholds; port as backend unit tests), feature tests: `features/items/ItemPages.test.tsx`, `AddItemDialog.test.tsx`, `Deal.test.tsx`, `features/alerts/{AlertRulesPanel,SnoozePanel}.test.tsx`, `features/compare/ComparePage.test.tsx`, `features/health/HealthPage.test.tsx`, `features/settings/SettingsPage.test.tsx` (all use the Mock, no real HTTP).

## 10. Risks / open questions

1. Absent-vs-null on PATCH (`targetPrice`): must be handled, else clearing a target (null) can't be told from "unchanged".
2. Bare-array request bodies (PUT alert-rules) and polymorphic `kind` discriminator with an optional `percent` - Jackson needs `@JsonTypeInfo(use=NAME, property="kind")` or a flat DTO; do not emit `percent: null` on non-percent kinds (types forbid it; harmless but unneeded).
3. `Instant` serialization format; avoid timestamps-as-numbers; BigDecimal as number not string.
4. Item `id` must be a string in JSON even if DB key is numeric.
5. Synchronous scraping on `POST .../check`, `/check` (all), `/preview`, `POST /items` may be slow (mock 250 ms); client has no timeout, shows busy state. Decide whether scraping is real or stubbed in first cut. If scraping fails on preview, return 400/502-style error with `detail` (UI shows message in the URL field).
6. Failed check semantics: respond 200 with ItemHealth whose item has lastError set, rather than 5xx.
7. `GET /api/sessions` must always return all 3 platforms; polling transitions must be real state not computed per request client side.
8. `GET /api/health` and `/api/deals` return one entry per item including OK; avoid N+1.
9. Item deletion cascades: history, alert rules, group membership. A group left with <2 items after delete remains (mock does not delete/validate it) - keep that behaviour.
10. CORS only if `VITE_API_BASE_URL` set to a different origin.
11. Backend `backend/` already exists (pom.xml, CLAUDE.md, src) - not examined here.
