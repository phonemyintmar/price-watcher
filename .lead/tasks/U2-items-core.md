# U2 — Items core, mock scraper, check pipeline, health

## Goal
Implement the item resource and the fetch ("check") pipeline with a MOCKED scraper, so the frontend in http mode can list/add/edit/delete items, preview URLs, view history and health, and trigger checks. Later units add deals/alert-rules/snooze (U3), alert engine + scheduler (U5) and a Telegram bot (U6) that reuses the services built here.

## Read first
- .lead/plan.md (decisions), .lead/tasks/U1-foundation.md (Worker report: persistence choice, schema, error handling, config)
- .lead/research/api-contract.md — endpoints #1–8, #10, #16, #17, #4, #22; DTOs; wire conventions; section 6 (server computations), 7 (scrape-triggering endpoints)
- .lead/research/domain-rules.md — platform detection, add validation, health classification + needsAttention + reasons, ATL/30d low, listing removed/parser broken, Shein variant
- backend/CLAUDE.md, docs/ files touched by U1 (see plan.md)

## Requirements
1. Platform detection from URL host (lazada.co.th, shopee.co.th, shein TH hosts per research) — also accept short-link hosts shp.ee and s.lazada.co.th by resolving them first.
2. `ShortLinkResolver` interface + HTTP implementation that follows redirects (HEAD/GET, bounded hops, timeout) to get the final product URL. Unit-test the non-network logic; network behaviour must be mockable in tests (no real network in tests).
3. `ProductScraper` (name your choice) interface returning a scrape result (title, image, price nullable, in-stock, listing removed flag, variant options for Shein preview, etc. — whatever UrlPreview/check need). Mock implementation:
   - deterministic-ish data derived from the URL (stable title per URL, plausible THB base price), small random walk per call;
   - configurable small probabilities (via @ConfigurationProperties, U1 skeleton) of out-of-stock and of "no price" (parser failure) so U5 alert rules can be exercised; defaults low; tests can force outcomes.
   - Clearly marked as the replacement point for Playwright + per-site parsers.
4. Check pipeline service (one item / all items): call scraper, record a price observation (price nullable), update item current price/stock/listing status/last check/last success, and the per-item counters needed for health (consecutive no-price). Expose a clean hook/event (e.g. an interface or Spring event) that U5's alert engine will subscribe to with previous+new observation — do not implement alerts here.
5. Health classification + reasons + needsAttention exactly per research (dead listing over parser-broken priority, stale thresholds, etc.). Used by #10, #16, #4, #22.
6. Endpoints #1–8, #10, #16, #17, #4, #22 with exact paths, shapes, status codes and error messages from the contract. Note: PATCH must distinguish absent `targetPrice` from explicit null. DELETE cascades (history, rules, compare membership). Add validation: 409 duplicate url+variant, Shein variant required, target > 0. Adding an item does an initial check (or whatever the contract/mock does — follow research). Default alert rules created on add if the contract says so.
7. Service layer usable by the Telegram bot later (add by URL with optional target, get, list with lowest-seen, remove, history).
8. Tests: unit tests for platform detection, health classification, add validation; WebMvc/integration tests for the endpoints' status codes and shapes. `./mvnw clean verify` green on JDK 25.
9. Smoke-test: start the app (local profile), add a Lazada and a Shopee URL via curl, check, fetch history/health; then stop it. Clean up the smoke-test rows afterwards.

## Must not change
frontend/; docs/ only via /document-changes; do not implement deals, alert-rules endpoints, snooze/mute (U3), compare/sessions/schedule (U4), alerts/scheduler (U5), Telegram (U6).

## Finish with
After implementing and verifying, run the /document-changes skill (make sure docs capture: mock scraper = replacement point for Playwright/login/parsers, with a concrete "what must be replaced later" list). Then append your detailed report to this file.

---
## Worker report

**Status: DONE** (2026-12-06). `./mvnw clean verify` on JDK 25 = BUILD SUCCESS, 61 tests (was 10), 0 failures. DB empty after tests and after smoke test.

### Design decisions
- Services return API records (`WatchedItem`, `ItemHealth`, ...; ids as `String`) not entities, so U6 can call them directly. Service methods take string ids; non-numeric or unknown id -> 404 "Item {id} not found." (contract: unknown id = 404, so `items/abc` is 404, not 400).
- Pure rules (platform detection, health) are static helpers ported 1:1 from `frontend/src/domain/` (not beans; no interface needed). Services/scraper/resolver are interface + impl per CLAUDE.md.
- Check pipeline status transitions (contract left them open): price found -> ACTIVE (recovers REMOVED/PARSER_BROKEN; REMOVED->ACTIVE resets removalDismissed), lastSuccessAt=now, lastError=null, streak=0; no price -> observation with NULL price, lastError "Price element not found on page.", streak+1, >=2 -> PARSER_BROKEN, last price/stock kept; removed -> REMOVED, "Listing not found (404).", no observation, streak=0; `ScrapeException` -> lastError=message only. lastCheckedAt always. Check endpoints always 200 with health.
- Add = fetch once (resolve short link -> detect -> canonical -> scrape with variant) -> validate (Shein size in variantOptions, target >0 rounded to 2dp and <= NUMERIC(12,2) max, 409 dup url+variant via `COALESCE(variant,'')`) -> save item + 5 default rules -> `ItemCheckService.record(...)` as the initial check (same code path as later checks). Initial check with no price is allowed (lastSuccessAt stays null, streak 1).
- Preview/add errors: unsupported -> 400 contract msg; short link unresolvable -> 400 "Could not open that short link. Paste the full product link instead."; scraper says removed -> 400 "That listing no longer exists. Check the link."; `ScrapeException` -> 502 "Could not read the product page: ...".
- Short-link hosts: shp.ee, s.shopee.co.th, s.lazada.co.th, c.lazada.co.th (the latter three also match platform hosts, but are resolved first to get the product URL). Resolver: JDK HttpClient per call, GET, no auto-redirect, manual hops (max 5, 5 s timeouts), stops once host leaves short-link set; hop function injectable for tests.
- Wire format: Jackson 3 defaults already give ISO instants, enum names, explicit nulls (verified in tests + curl). Added `config/JacksonConfig`: BigDecimal written as plain number with trailing zeros stripped (`1290`, `1290.5`) — otherwise DB values serialize as `1290.00` and in-memory values as `1290`.
- PATCH: `ItemUpdate` setter class records presence of `targetPrice` (Jackson calls the setter for explicit null). `notes: null` = unchanged.
- History: only observations with a price, inclusive [from,to], ascending; open ends use fixed bounds (EPOCH / 9999-12-31) to avoid binding typeless null params in native queries.

### Files (backend/)
- Added `domain/HealthStatus`, `domain/Money` (formatThb, en-US grouping, max 2 dp, HALF_UP), `domain/ProductUrls` (parse, detectPlatform, isShortLink, canonical).
- Added `scrape/`: `ProductScraper`, `ScrapeResult`, `ScrapeException`, `MockProductScraper` (marked REPLACEMENT POINT), `MockScraperProperties` (`price-watcher.mock-scraper.*`), `ShortLinkResolver`, `HttpShortLinkResolver`, `ShortLinkException`.
- Added `item/`: records `WatchedItem`, `PricePoint`, `PriceLow`, `ItemSummary`, `ItemHealth`, `UrlPreview`, `NewItem` (also POST body), class `ItemUpdate` (PATCH body); `HealthClassifier` (classify + needsAttention); `ItemCheckService`/`ItemCheckServiceImpl`; `ItemService`/`ItemServiceImpl`; `ItemCheckedEvent`.
- Added `web/ItemController` (#1-8, #10, #16, #17), `web/HealthController` (#22). (#4 = POST /api/items/check.)
- Added `config/JacksonConfig`.
- Changed `persistence/WatchedItemRepository` (+findAllOrdered, findAllIds, isWatched), `persistence/PriceObservationRepository` (+findLatest, findPricedBetween, findLowestInStockPerItem) — native queries.
- Changed `src/main/resources/application.yaml` (+mock-scraper defaults 0.03 / 0.02 / 3%). No schema change.
- Tests added: `domain/ProductUrlsTests` (24), `item/HealthClassifierTests` (7), `scrape/HttpShortLinkResolverTests` (4), `scrape/MockProductScraperTests` (4), `item/ItemApiTests` (12; SpringBootTest + MockMvc + rollback, scraper & resolver `@MockitoBean`): wire format (string id, ISO instants, explicit nulls, numbers), default rules, event, add validation (unsupported, Shein size, target, 409 incl. null variant), preview + short link + resolver failure, 404s, PATCH absent vs null, DELETE 204 + cascade (history, rules, alert state, group membership; group kept), history range/order/no-price exclusion/bad param, parser-broken transition + recovery, removed + keep, ScrapeException recorded, health list + stale reason + check-all.

### Smoke test (PowerShell-started jar, local profile)
Added Lazada (`...i111.html?spm=x` -> canonical, target 1500) and Shopee (scheme-less) items -> 200; dup -> 409; Shein w/o size -> 400 "Pick a size: XS, S, M, L, XL."; Shein preview -> variantRequired true; check one / check all -> OK; history full + `from` filter; health one/all; PATCH targetPrice null; keep on active -> 409; `/items/nope` -> 404; DELETE both -> 204; list empty. App stopped; all tables back to 0 rows.

### Hook for U5: `com.pm.price_watcher.item.ItemCheckedEvent`
Spring application event published inside each check's transaction (also for the initial check on add): `itemId`, `previous` (latest observation before the check, null if none), `current` (recorded observation, null if removed/not fetched; `price` null = no price), `item` (WatchedItem after the check). Use `@EventListener` for alert-state updates (same tx) and `@TransactionalEventListener(AFTER_COMMIT)` for sending. Pipeline owns `item_alert_state.consecutive_no_price` (row created on first check); U5 owns the other columns incl. `scraper_broken_alerted` (reset when it sees `current.price != null`). Decide whether `previous == null` (add) may alert. Scheduler should call `ItemCheckService.check(long)` per item (own tx) or `ItemService.checkAll()`.

### Reusable by U6 (`ItemService`)
`add(new NewItem(url, variant, target, null))` (resolves short links, validates, ApiException messages are user-ready), `get(id)`, `list()`, `listWithLowestSeen()` -> `ItemSummary(item, lowestSeen PriceLow|null)`, `delete(id)`, `history(id, from, to)`, `health(id)`, `check(id)`, `checkAll()`, `preview(url)`. `Money.formatThb` for prices, `HealthClassifier.needsAttention`.

### Docs (/document-changes ran)
- Created `docs/CHECK_PIPELINE.md` (link -> platform -> scrape flow, transitions table, ItemCheckedEvent, mock scraper, concrete "What must be replaced later" list: real Playwright scraper + per-site parsers, error mapping, login sessions, scraping outside tx, JS short links, category).
- Updated `docs/API.md` (Backend side: wire format/JacksonConfig, string ids, PATCH presence, check endpoints 200/502), `docs/BACKEND.md` (layout block, mock-scraper config rows, endpoint-test flush/clear gotcha, HttpClient-in-sandbox note), `docs/DATABASE.md` (item_alert_state ownership of consecutive_no_price), `docs/DOMAIN_RULES.md` (Backend ports section), `docs/OVERVIEW.md` (backend status line, map entry + API.md description).

### Notes / concerns
- Frontend `detectPlatform` rejects `shp.ee` client-side, so the Add dialog may not let users paste shp.ee links even though the backend accepts them (frontend change out of scope).
- Scraping happens inside the DB transaction (marked `shortcut:`); fine for the mock, move out with the real scraper.
- U3 needs `PriceLow`, `Money.formatThb` and `PriceObservationRepository.findLowestInStockPerItem` (all-time-low tie rule already matches). `GET /api/items/{id}/deal`, alert-rules endpoints etc. not implemented (U3).
