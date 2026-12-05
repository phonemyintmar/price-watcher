# U1 — Foundation: tooling, domain model, API abstraction, mock backend

## Goal
Lay the non-visual foundation every page builds on: tooling (tests/type-check), domain types, pure domain logic, and a swappable API layer (mock now, Spring Boot HTTP later).

## Context
- Read .lead/research/frontend-setup.md (Vite 8 + React 19 + TS 7, oxlint, npm, no router/chart/test libs, no test runner).
- frontend/CLAUDE.md asks for YAGNI/minimal abstractions. EXCEPTION (explicit user decision): the user wants an abstract API layer so mock can be swapped for the real backend. Build exactly that abstraction; stay lean everywhere else.
- docs/ is empty. Repo is NOT a git repo.

## User decisions
- Data: mock API with realistic seed data now; must be trivially switchable to real HTTP API (Spring Boot, coming immediately after). "Have abstract classes to change from mock to actual API."
- English UI, prices in THB (฿).
- Platforms: Lazada (lazada.co.th), Shopee (shopee.co.th), Shein (Thailand; Shein items are clothing only and are watched for a specific size/variant).

## Requirements
1. Tooling: add a test runner (Vitest + Testing Library + jsdom is expected), `test` and `typecheck` npm scripts; enable TS strict mode. Add libraries later units need: a router (react-router) and a charting library suitable for a line chart with a horizontal reference line and point markers (e.g. Recharts — worker's choice, must work with React 19). Keep `build` and `lint` passing.
2. Domain types (single module): Platform; WatchedItem (id, platform, url, title, image, shop, category, variant/size for Shein, currentPrice, originalPrice/list price if any, targetPrice, inStock, listing status: active | removed | parser_broken etc., lastCheckedAt, lastSuccessAt, lastError, snoozedUntil / muted, createdAt); PricePoint (timestamp, price, inStock); AlertRule kinds: AT_OR_BELOW_TARGET, PERCENT_DROP (with percent), ALL_TIME_LOW, BACK_IN_STOCK, PRICE_INCREASE — each enabled/disabled, multiple per item; CompareGroup (id, name, itemIds; Shein only allowed if clothing); HealthStatus per item (ok / stale / parser_broken / dead_listing with reasons); PlatformSession (platform, status: logged_in | expired | not_logged_in | login_in_progress, lastVerifiedAt, profile/account label); ScheduleSettings (intervalHours 4–6, jitterSeconds range, saleMode hourly toggle, optional saleMode until date).
3. Pure domain logic with unit tests: all-time low (value + date), 30-day low, 30-day median, deal verdict comparing today's price to 30-day median (e.g. GREAT/REAL DEAL when meaningfully below median, NORMAL near median, FAKE/INFLATED when the advertised discount vs originalPrice is large but price is ~at or above median; include insufficient-data case) with a short human explanation; cheapest-in-group (ignore out-of-stock / removed items, handle ties and empty); platform detection from URL (incl. short links like s.shopee.co.th, c.lazada.co.th, th.shein.com / m.shein.com); health classification (stale if last success older than ~2× schedule interval, etc.). Document thresholds as named constants.
4. API layer: an abstract contract (abstract class or interface — user asked for abstract classes) `PriceWatcherApi` covering: items (list, get, preview URL before adding → returns detected platform/title/variants/sizes, add, update target/notes, delete), price history (by item, range), deal assessment (per item — API returns it; mock computes via domain logic), alert rules (get/save per item), snooze (snooze N days, mute indefinitely, unmute), compare groups (list, create, update/link/unlink, delete — response includes cheapest), health (list, check now per item, check all), removed listings (keep/dismiss vs delete), platform sessions (list, start login, refresh/verify status), schedule settings (get/update).
   - `MockPriceWatcherApi`: realistic seed (~10–14 items across all three platforms, 90+ days of price history with sales spikes like 11.11/12.12, at least one fake-discount case, one removed listing, one parser-broken, one stale, one out-of-stock, at least two compare groups including a Shein clothing item), simulated latency, persistence in localStorage with a reset option, "check now" simulates a fetch that updates lastCheckedAt and occasionally a price.
   - `HttpPriceWatcherApi`: real implementation using fetch against a configurable base URL (VITE_API_BASE_URL) with REST paths under /api/... and JSON; this is the skeleton the Spring Boot backend will implement — keep endpoint paths in one obvious place and document them. Not tested against a server.
   - Selection via env (e.g. VITE_API_MODE=mock|http, default mock) through one factory/provider; UI code must only depend on the abstract contract.
   - Add a Vite dev proxy for /api to a configurable backend (default http://localhost:8080) so http mode works locally later.
5. A small React data-access pattern for pages (e.g. a context providing the api instance plus simple hooks, or a query library if you judge it clearly worth it). No UI pages/styling in this unit.

## Must not
- No page UI, no styling work (U2 owns design via the frontend-design skill). Do not touch src/App.tsx beyond what's needed to keep build passing.
- No scraping/parsing code.

## Done when
- `npm run typecheck`, `npm run lint`, `npm run test`, `npm run build` all pass in frontend/.
- Unit tests cover domain logic and key mock API behaviors (add/delete, snooze, rules save, check now, cheapest).
- `.env.example` documents VITE_API_MODE and VITE_API_BASE_URL.
- /document-changes has run.

## Worker report
(append below)

### U1 report (worker)

**Status:** done. All checks pass in `frontend/`: `npm run typecheck` (tsc -b, strict) 0 errors; `npm run lint` (oxlint) 0 warnings/errors; `npm run test` 8 files / 81 tests passed; `npm run build` ok (243 kB JS, 76.6 kB gzip). `dist/` removed afterwards.

**Libraries added**
- deps: `react-router` ^8.5.3, `recharts` ^3.11.3 (+ `react-is` ^19.3.1, its peer). Both declare React 19 peers.
- devDeps: `vitest` ^5.1.2, `jsdom` ^31, `@testing-library/react` ^16.3.3, `@testing-library/dom` ^10.4.2, `@testing-library/jest-dom` ^8.

**Files changed / added (all under frontend/ unless noted)**
- `package.json` / `package-lock.json`: scripts `typecheck` (`tsc -b`), `test` (`vitest run`); deps above.
- `tsconfig.app.json`, `tsconfig.node.json`: `"strict": true` explicitly.
- `vite.config.ts`: `/api` dev proxy to `API_PROXY_TARGET` (loadEnv, default `http://localhost:8080`, non-VITE_ so it stays out of the bundle); Vitest config (jsdom, setup file).
- `.env.example`: `VITE_API_MODE` (mock|http, default mock), `VITE_API_BASE_URL` (empty = same origin via proxy), `API_PROXY_TARGET`.
- `src/env.d.ts`: typed `ImportMetaEnv`.
- `src/main.tsx`: wraps `<App>` in `<ApiProvider>` (App.tsx untouched).
- `src/domain/types.ts`: all domain types (Platform, ItemCategory, ListingStatus, WatchedItem, PricePoint, PriceLow, AlertRule union, DealVerdict/DealAssessment, CompareGroup/CompareGroupView/CheapestResult, HealthStatus/ItemHealth, SessionStatus/PlatformSession, ScheduleSettings). UPPER_CASE enum values (Java enum names), ISO timestamps, THB numbers.
- `src/domain/pricing.ts`: `allTimeLow`, `recentLow`, `recentMedian` (median of daily Bangkok closes), `assessDeal` (verdict + explanation), `formatThb`; thresholds as named constants.
- `src/domain/platform.ts`: `detectPlatform` (Lazada/Shopee incl. subdomain short links; Shein only th./m.shein.com; lookalike hosts rejected).
- `src/domain/compare.ts`: `cheapestInGroup` (skips OOS/removed/broken, ties, empty), `compareGroupProblem` (>=2 items, Shein only in all-clothing groups).
- `src/domain/health.ts`: `classifyHealth` (DEAD_LISTING > PARSER_BROKEN > STALE > OK, all reasons; stale = 2x normal interval).
- `src/domain/schedule.ts`: interval/jitter limits + `scheduleProblem`.
- `src/domain/alerts.ts`: rule kinds, `DEFAULT_ALERT_RULES`, `alertRulesProblem` (validates untyped input).
- `src/api/PriceWatcherApi.ts`: abstract class contract + `UrlPreview`, `NewItemInput`, `ItemUpdate`, `HistoryRange`, `CompareGroupInput`, `ApiError`.
- `src/api/endpoints.ts`: every REST path + the endpoint table in a comment.
- `src/api/HttpPriceWatcherApi.ts`: fetch implementation (JSON, 204, Spring `detail`/`message` errors -> ApiError, network error -> status 0).
- `src/api/mock/seed.ts` + `MockPriceWatcherApi.ts`: deterministic seed, latency, localStorage persistence + `reset()`, validation mirroring backend, simulated check-now and login.
- `src/api/createApi.ts`: the env-based factory. `src/api/ApiProvider.tsx` + `src/api/hooks.ts`: `ApiContext`, `useApi()`, `useApiQuery(load, deps)` (loading derived per request key, stale responses ignored, `reload()`).
- `src/test/setup.ts` (jest-dom matchers, RTL cleanup, localStorage clear), `src/test/fixtures.ts` (`makeItem`).
- Tests: `src/domain/{pricing,platform,compare,health,rules}.test.ts`, `src/api/mock/MockPriceWatcherApi.test.ts`, `src/api/HttpPriceWatcherApi.test.ts`, `src/api/hooks.test.tsx`.

**Public API contract (`PriceWatcherApi`)**
listItems, getItem, previewUrl, addItem, updateItem (targetPrice/notes), deleteItem (also unlinks from groups), getPriceHistory(itemId, {from?,to?}), getDealAssessment, getAlertRules, saveAlertRules (replace whole list), snoozeItem(itemId, days), muteItem, unmuteItem (clears mute + snooze), listCompareGroups, createCompareGroup, updateCompareGroup (link/unlink = new itemIds), deleteCompareGroup, listHealth, checkItemNow, checkAllNow, keepRemovedItem, listSessions, startLogin(platform), verifySession(platform), getSchedule, updateSchedule. Mock-only extra: `reset()`.

**REST endpoints** (source of truth `frontend/src/api/endpoints.ts`, also in docs/API.md)

| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | /api/items | | WatchedItem[] |
| POST | /api/items | NewItemInput | WatchedItem |
| POST | /api/items/preview | {url} | UrlPreview |
| POST | /api/items/check | | ItemHealth[] |
| GET | /api/items/{id} | | WatchedItem |
| PATCH | /api/items/{id} | ItemUpdate | WatchedItem |
| DELETE | /api/items/{id} | | 204 |
| GET | /api/items/{id}/history | ?from=&to= | PricePoint[] |
| GET | /api/items/{id}/deal | | DealAssessment |
| GET/PUT | /api/items/{id}/alert-rules | AlertRule[] (PUT) | AlertRule[] |
| POST | /api/items/{id}/snooze | {days} | WatchedItem |
| POST | /api/items/{id}/mute | | WatchedItem |
| POST | /api/items/{id}/unmute | | WatchedItem |
| POST | /api/items/{id}/check | | ItemHealth |
| POST | /api/items/{id}/keep | | WatchedItem |
| GET/POST | /api/compare-groups | CompareGroupInput (POST) | CompareGroupView[] / CompareGroupView |
| PUT/DELETE | /api/compare-groups/{id} | CompareGroupInput (PUT) | CompareGroupView / 204 |
| GET | /api/health | | ItemHealth[] |
| GET | /api/sessions | | PlatformSession[] |
| POST | /api/sessions/{platform}/login | | PlatformSession |
| POST | /api/sessions/{platform}/verify | | PlatformSession |
| GET/PUT | /api/settings/schedule | ScheduleSettings (PUT) | ScheduleSettings |

**Seed (mock)**: 13 items (5 Lazada, 5 Shopee, 3 Shein) with 121 daily points each, dips on double-day sales and paydays. item-1 Lazada AirPods = REAL_DEAL; item-3 Xiaomi vacuum = FAKE_DISCOUNT; item-8 Shein skirt = out of stock; item-9 = PARSER_BROKEN; item-10 = STALE; item-11 = REMOVED; item-12 snoozed; item-13 muted with two PERCENT_DROP rules. group-1 AirPods (Lazada+Shopee), group-2 tees (Shein+Shopee+Lazada, cheapest item-6). Sessions: Lazada logged in, Shopee expired, Shein not logged in.

**Docs (/document-changes ran)**: created `docs/OVERVIEW.md` (project overview, docs map, frontend tooling), `docs/API.md` (layer architecture, mode switching, wire conventions, endpoint table, mock behaviour), `docs/DOMAIN_RULES.md` (deal/health/compare/platform rules + limits the backend must reproduce). Not documented: individual type fields, test layout (self-evident).

**Decisions / deviations / notes for later units**
- Enum values are UPPER_CASE (brief wrote some lowercase, e.g. `logged_in`) to match Java enums.
- Deal verdict adds `PRICIER_THAN_USUAL` (above median without a discount claim) besides REAL_DEAL/NORMAL/FAKE_DISCOUNT/INSUFFICIENT_DATA.
- No separate link/unlink endpoints: `updateCompareGroup` with the new `itemIds` covers both (groups need >= 2 items; deleting an item can leave a group with fewer).
- `ItemHealth` embeds the full `WatchedItem`; `checkItemNow`/`checkAllNow` return ItemHealth.
- Item category is a fixed union (`CLOTHING|ELECTRONICS|HOME|BEAUTY|OTHER`) so the Shein-clothing rule is checkable.
- `imageUrl` is null in the seed (no external images); U2/U3 need a placeholder.
- No query library: small `useApiQuery` hook (shortcut comment: move to TanStack Query if pages start sharing data).
- `ApiProvider` in main.tsx means the mock seeds localStorage on first app load.
- Brief's "skip" list: no `shp.ee` short links (region unclear), no snooze-expiry handling beyond storing `snoozedUntil`, sale mode auto-off is not simulated.
