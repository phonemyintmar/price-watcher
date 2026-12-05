# U5 — Cross-cutting polish (shared files) from U3/U4 concerns

## Goal
Resolve issues U3/U4 couldn't fix because they were barred from shared files, and make the API contract backend-ready (no N+1).

## Context
Read the reports in .lead/tasks/U1-foundation.md, U2-design-shell.md, U3-items.md, U4-compare-health-settings.md (sections "Deviations / concerns"), frontend/CLAUDE.md, and docs/ (OVERVIEW, API, DOMAIN_RULES, FRONTEND_UI). No other Worker is running; you may edit any frontend file.

## Requirements
1. Health nav count refreshes right after in-page actions that change health (Check now, Check all, keep/delete removed listing, add/delete item), not only on navigation. Choose a simple mechanism (e.g. a shared refresh signal/invalidation in the data layer); avoid a heavy refactor.
2. Jitter (and any other schedule) validation messages are user-friendly plain English (e.g. "Jitter 'from' must be less than or equal to 'to', max 900 seconds"), keeping tests green.
3. Shared SelectField fills its container width (fix in ui/Field styles); remove U3's local workaround if now redundant.
4. Move MAX_SNOOZE_DAYS (and any similar duplicated limit) into domain/ and import it from the mock and features/alerts — single source of truth.
5. FAKE_DISCOUNT explanation never reads "0% above": phrase it naturally when the price ≈ median (e.g. "about the same as the usual 30-day median").
6. Watchlist N+1: add a batch way to get deal verdicts for the watchlist (e.g. list endpoint returning verdicts for all items, or items list including verdict) in the abstract contract, mock and HTTP impl + endpoint table; Watchlist uses it.
7. Item detail shows "Stale" when applicable (consistent with the Health page classification), using the cleanest available data source (e.g. a per-item health method, or schedule + domain classification).

## Must not
- Change UX/design beyond these points; break existing tests (update them when behavior intentionally changes).

## Done when
- typecheck, lint, test, build pass; tests added/updated for 1, 2, 5, 6, 7.
- Quick visual check in the Browser pane (existing Vite on :5173 if running, else start one on 5174 and stop it after): Health count updates after Check now on a stale item; watchlist loads with verdicts; no console errors.
- /document-changes has run (update existing docs: API.md endpoint table, DOMAIN_RULES, FRONTEND_UI).

## Worker report
(append below)

### U5 report (worker)

**Status:** done. In `frontend/`: `npm run typecheck` 0 errors; `npm run lint` (oxlint) clean, exit 0; `npm run test` 18 files / 142 tests passed (was 137; 5 new tests plus several tightened); `npm run build` ok (main 328 kB / 104 kB gzip, lazy PriceChart 421 kB). `dist/` removed afterwards (it wasn't there before). /document-changes ran.

**Files changed (all under frontend/src)**
1. Health nav count refresh
   - `api/hooks.ts`: new `HealthChangedContext` (default no-op) + `useHealthChanged()`; `useApiQuery`'s `reload` is now stable (`useCallback`) so it can go through context without re-rendering consumers.
   - `app/AppShell.tsx`: wraps `<Outlet>` in `<HealthChangedContext value={health.reload}>`.
   - `pages/HealthPage.tsx`: calls it after Check now, Check all, Keep watching and delete of a removed listing.
   - `pages/WatchlistPage.tsx`: calls it after add and delete. (Item detail delete navigates to `/`, which already refetches, so no call there.)
2. Schedule messages: `domain/schedule.ts` jitter check split into four plain-English messages ("Jitter 'from' and 'to' must be whole seconds.", "Jitter 'from' can't be negative.", "Jitter 'from' must be less than or equal to 'to'.", "Jitter 'to' can be at most 900 seconds."). Interval / date messages were already plain and are unchanged.
3. SelectField width: `ui/Field.module.css` `.control select { width: 100% }`; removed U3's `.toolbar select` workaround from `features/items/Items.module.css`.
4. `MAX_SNOOZE_DAYS` now lives in `domain/alerts.ts`; imported by `api/mock/MockPriceWatcherApi.ts` and `features/alerts/SnoozePanel.tsx`; removed from the mock module and `features/alerts/snooze.ts`. No other duplicated limits found (drop %, interval and jitter limits were already imported from domain).
5. `domain/pricing.ts`: FAKE_DISCOUNT says "N% above" only when the rounded diff is >= 1 and above; otherwise "about the same as the usual 30-day median" (item-3 now reads "฿8,990 is about the same as the usual 30-day median of ฿8,977.5").
6. Watchlist N+1: new contract method `listDealAssessments(): DealAssessment[]` = `GET /api/deals` (`api/PriceWatcherApi.ts`, `api/endpoints.ts` incl. the doc table, `api/HttpPriceWatcherApi.ts`, mock computes `assessDeal` for every item). `WatchlistPage` fetches `listHealth()` and `listDealAssessments()` in parallel and matches by `itemId`; a failed deals call still renders the list without pills (as before).
7. Stale on item detail: new contract method `getItemHealth(id): ItemHealth` = `GET /api/items/{id}/health` (same classification as `/api/health`; mock reuses its `health()` helper; 404 for unknown ids). `pages/ItemDetailPage.tsx` loads the item through it (replacing `getItem`) and passes `status` to `ItemFlags`; the now-unused `listingHealth` was deleted from `features/items/items.ts`.

**Tests added/updated**
- `App.test.tsx`: new "refreshes the Health count right after an in-page check" (count drops by 1 after Check now on item-10, no navigation). (1)
- `domain/rules.test.ts`: schedule cases now assert the exact message, plus a non-integer jitter case; `features/settings/SettingsPage.test.tsx` asserts the new jitter text. (2)
- `domain/pricing.test.ts`: fake-discount explanation asserted in full; new case for 0.3% above ("about the same as") and 4% above. (5)
- `api/mock/MockPriceWatcherApi.test.ts`: seed test uses `listDealAssessments` (one per item, equal to the per-item result) and `getItemHealth` (equals the list entry, 404 for unknown). `api/HttpPriceWatcherApi.test.ts`: paths/methods for `/api/deals` and `/api/items/{id}/health`. `features/items/ItemPages.test.tsx`: watchlist never calls `getDealAssessment`; detail page of item-10 shows "Stale". (6, 7)

**Visual check** (Browser pane attached to the existing Vite on :5173, confirmed it serves this folder; nothing started, nothing to stop): Health page showed count 3; Check now on the stale Samsung SSD turned the row Healthy and the nav badge to 2 while staying on /health. Watchlist: 13 items with verdict pills (3 Real deal, 3 Fake discount mentions, normal ones); at 375 px the Platform/Sort selects fit their cells without the old workaround. `/items/item-3`: new fake-discount wording. `/items/item-11`: "Listing removed" + "Out of stock" via `getItemHealth`. No console errors from current page loads. Note: the first load hit a Vite transform cached while `hooks.ts` was being written (empty module → "does not provide an export named HealthChangedContext"); touching the file fixed it, not a code issue. Stale on the detail page was verified by the unit test only, because my Check now had already fixed item-10 in the browser's mock data (I didn't reset the mock data).

**Docs (/document-changes)**: `docs/API.md` (endpoint table +2 rows; wire conventions for `/api/deals` and `/api/items/{id}/health`; pointer to `useHealthChanged` in the data-access notes); `docs/DOMAIN_RULES.md` (fake-discount wording rule, plain-English schedule messages, `MAX_SNOOZE_DAYS` now in `alerts.ts`); `docs/FRONTEND_UI.md` (stale sections updated in place: shell nav-count refresh mechanism, watchlist data, detail-page health, snooze limit, Health page state). `docs/OVERVIEW.md` map unchanged (descriptions still accurate). Not documented: the SelectField width fix (CSS comment covers it).

**Deviations / concerns**
- `getItem` stays in the contract (tests use it) though no page calls it now.
- The mock data in the shared browser (localStorage) has item-10 checked, so it's no longer stale there; use the Mock data → Reset pill to get the seed back.

### Final-review fixes (worker)

1. **Mock class out of the UI**: `frontend/src/api/PriceWatcherApi.ts` now declares an optional `reset?(): void` (only the mock implements it, and having it means mock mode). `frontend/src/app/AppShell.tsx` no longer imports `MockPriceWatcherApi`. It shows the pill when `api.reset` exists, and confirming calls `api.reset()` and then bumps the `<main>` key, the same order as before. No non-test file outside `src/api/` imports the mock now. `frontend/src/App.test.tsx`: the reset test passes its own mock instance, and a new test checks that `HttpPriceWatcherApi` shows no "Mock data" pill.
2. **README**: `frontend/README.md` replaces the Vite template. It covers what the app is, the scripts, the env vars (`VITE_API_MODE`, `VITE_API_BASE_URL`, `API_PROXY_TARGET`), the dev proxy to :8080, and a pointer to `docs/`.
3. **/document-changes ran**: `docs/OVERVIEW.md` (the stale "installed for later pages" line now describes react-router/recharts as used, plus a README pointer); `docs/FRONTEND_UI.md` (mock pill detection via the optional `reset()`); `docs/API.md` (Mock backend: `reset()` is an optional contract member; only `createApi()` constructs the mock, and nothing outside `src/api/` should import it).

**Checks:** typecheck 0 errors; oxlint exit 0; 18 files / 143 tests passed; build ok, `dist/` removed.
