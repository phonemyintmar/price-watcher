# U3 — Watchlist + Item detail (chart, deal badge, alert rules, snooze/mute)

## Goal
Implement the core item experience: see all watched items, add/delete items, and on each item's page see the price history, deal verdict, alert rules and snooze controls.

## Context
- Read .lead/tasks/U1-foundation.md (API contract, domain logic, hooks) and .lead/tasks/U2-design-shell.md (UI conventions, primitives, folder layout), plus docs/ files they produced.
- Runs IN PARALLEL with U4. You may only edit: the Watchlist page file, the Item detail page file, and new files under your own feature folders (e.g. features/items/, features/alerts/). Do NOT edit shared primitives, the shell, routes, API layer or domain logic; if you need a change there, build it locally in your feature folder or report it as a concern.

## Requirements
### Watchlist (/)
- List/grid of items: image, title, platform badge, shop, current price (THB) with original price if discounted, target price, distance to target, stock state, deal verdict pill, status flags (removed / parser broken / stale / snoozed / muted), last checked.
- Filter by platform, text search, sort (e.g. closest to target, biggest drop, recently checked).
- Add item flow: paste URL → platform auto-detected (error on unsupported URL) → preview (title, image, price, variants) → for Shein: must pick a size/variant (clothing only) → set target price (pre-filled suggestion e.g. 30-day low or 10% below current is fine) → save. Default alert rules created per U1 behaviour.
- Delete item with confirmation.
- Empty state.

### Item detail (/items/:id)
- Header: image, title, platform, shop, link out to the listing (new tab), variant/size for Shein, current price, stock.
- Price history chart: line of price over time; horizontal target line (labelled); marker for all-time lowest price and for 30-day low (labelled with price/date); tooltip; range selector (30d / 90d / all); out-of-stock periods visually distinguishable if data allows.
- "Is this a real deal?" badge: verdict from the API/domain (today vs 30-day median), showing median, today's price, the % difference and short explanation; flags "fake discount" when advertised discount is large but price ≈ normal.
- Edit target price inline.
- Alert rules panel: all five kinds (at/below target, % drop with configurable %, all-time low, back in stock, price went up), each toggleable, multiple active at once; save via API; show validation (e.g. % between 1–90).
- Snooze/mute: snooze for X days (presets 1/3/7 + custom), mute indefinitely, unmute; show "snoozed until <date>" state; also reflected on watchlist.
- Loading / error / not-found states.

## Done when
- typecheck, lint, test, build pass. Component tests for: add-item flow (incl. Shein size required, unsupported URL), alert rules toggle+save, snooze/unmute, deal badge states.
- Verify in the running app (preview tools / dev server) that both pages render with mock data, chart shows target line + both markers, and no console errors; include what you checked in the report.
- /document-changes has run.

## Worker report
(append below)

### U3 report (worker)

**Status:** done. In `frontend/`: `npm run typecheck` 0 errors; `npm run lint` (oxlint) 0 warnings/errors; `npm run test` 18 files / 137 tests passed (5 files / 26 tests are U3's); `npm run build` ok — main chunk 328 kB (104 kB gzip) + lazy `PriceChart` chunk 421 kB (119 kB gzip), no >500 kB warning. `dist/` removed afterwards. /document-changes ran.

**Files (all under frontend/src; only my allowed paths touched)**
- `pages/WatchlistPage.tsx` (replaced placeholder): loads `listHealth()` (items + health status incl. stale) and one `getDealAssessment` per item; toolbar with search (title/shop/variant), platform select, sort (closest to target / biggest drop vs 30-day median / recently checked); count line; empty state and "no items match" with Clear filters; Add item dialog; delete via `ConfirmDialog`.
- `pages/ItemDetailPage.tsx` (replaced placeholder): loading state keeps h1 "Item" (App.test expects it), 404 → "Item not found" state, other errors → `ErrorState` with retry. Header: title, platform badge, shop, size/variant, "Open on <platform>" (new tab, `noopener noreferrer`, SR text), Delete (confirm → back to `/`). Price summary (large `Price` with deal sticker on REAL_DEAL, In stock / flags, inline target edit, last checked + last error, notes). Price history panel with 30d / 90d / All (`aria-pressed`). Right column: deal panel, alert rules, snooze/mute. Item kept in local state, replaced by each mutation's returned item. `PriceChart` lazy-loaded (`React.lazy` + `Suspense`).
- `features/items/`
  - `items.ts`: `WatchlistRow`, `filterAndSort`, `SORT_LABEL`, `parseTarget`, `listingHealth`.
  - `WatchlistItem.tsx`: "shelf ticket" row — image, title (stretched link to detail), platform/shop/variant, flags; perforated price stub with `Price` (struck original, sticker when REAL_DEAL or at/below target), target distance, verdict pill, last checked, Delete.
  - `ItemFlags.tsx`: health badge (removed / can't read / stale), Out of stock, Muted / "Snoozed until …".
  - `Deal.tsx`: verdict labels + tones (REAL_DEAL→deal yellow, FAKE_DISCOUNT→error, PRICIER→warn, NORMAL/INSUFFICIENT→neutral), `DealPill`, `DealPanel` (stamp, API explanation, Today / 30-day median / Difference / Shop claims — struck through on FAKE_DISCOUNT).
  - `PriceChart.tsx`: Recharts step line; dashed target `ReferenceLine` labelled "Target ฿X" (placed on the side away from the low labels); `ReferenceDot`s for all-time low (filled) and 30-day low (ring), labelled "All-time ฿X" / "30-day ฿X" under the dot, anchored away from each other/edges; combined marker when same point; lows outside the range only in the legend; legend with full price + date; custom tooltip (price, date/time, Out of stock); out-of-stock spans shaded (`ReferenceArea`).
  - `TargetPrice.tsx`: `TargetDistance` ("฿390 to go (6%)" / "฿X under" / "At target") and `TargetPriceEditor` (inline; empty = no target; > 0 validation; API errors shown).
  - `AddItemDialog.tsx`: URL → client-side `detectPlatform` (unsupported → field error, no API call) → `previewUrl` → preview card (image, title, platform, shop, price) → Size select (required when `variantRequired`, i.e. Shein) → target pre-filled at 10% below current → `addItem`; API errors (e.g. 409 duplicate) shown in the dialog. Mounted only while open so each opening starts blank.
  - CSS: `Items.module.css`, `ItemDetail.module.css`, `Deal.module.css`, `PriceChart.module.css` (tokens only).
- `features/alerts/`
  - `AlertRulesPanel.tsx`: all five kinds as `Toggle`s with descriptions (target text uses the current target or warns there is none); PERCENT_DROP rows with % field (1–90 validation, Save disabled while invalid or unchanged), multiple % drops (add / remove); missing kinds are added as disabled rows; saves the whole list; "Alert rules saved." / error.
  - `SnoozePanel.tsx` + `snooze.ts`: presets 1/3/7 days, custom days (1–365 validation), Mute indefinitely; muted / "Snoozed until <date>" states with Unmute (clears both). `activeSnooze` ignores expired `snoozedUntil`.
  - `Alerts.module.css`.
- Tests: `features/items/AddItemDialog.test.tsx` (unsupported URL, Lazada preview + suggested target + add, Shein size required, target validation, duplicate error), `features/items/Deal.test.tsx` (real deal, fake discount, insufficient data, pill labels), `features/items/ItemPages.test.tsx` (watchlist list/flags/verdicts, filter+search+sort, delete, add; detail render, inline target edit, not found, delete → watchlist), `features/alerts/AlertRulesPanel.test.tsx` (five kinds, toggle+save persisted, % validation, multiple % drops + remove, save error), `features/alerts/SnoozePanel.test.tsx` (preset snooze → unmute, custom validation, mute/unmute, seeded snooze).

**Visual verification** (Browser pane attached to the existing Vite on :5173 serving this folder; no server started by me): Watchlist at desktop and 375px mobile (tickets, flags: Listing removed/Out of stock/Can't read page/Stale/Muted/Snoozed, verdict pills, deal stickers); `/items/item-1` chart shows the dashed "Target ฿6,500" line, all-time low (9 Sept) and 30-day low (11 Nov) markers with labels, 90d/All ranges; `/items/item-8` shaded out-of-stock span and all-time low outside the 90d range listed in the legend only; `/items/item-3` (mobile) Fake discount stamp with struck "44% off", target below the lows labelled underneath its line; `/items/item-13` Muted state; Add item dialog with a Shein link showing the Size-required error (cancelled, nothing saved). Fixed during verification: overlapping chart labels, dialog form overflow, toolbar select overflowing on phones. Console: no errors or warnings.

**Docs (/document-changes)**: appended "Watchlist and item detail" section to `docs/FRONTEND_UI.md` (watchlist data source + N+1 deal calls, detail-page state model, no staleness on detail, lazy chart and where lows come from, alert-rules list always saved with all five kinds, snooze expiry semantics and the duplicated 365-day limit); updated the FRONTEND_UI.md line in the `docs/OVERVIEW.md` map. Not documented: chart label placement, verdict tone mapping, component props (self-evident from code).

**Deviations / concerns**
- `SelectField` (shared `ui/Field`) overflows a narrow grid cell because a `<select>`'s min-content is its longest option; I worked around it locally (`.toolbar select { width: 100% }`). Suggest moving `width: 100%` into `ui/Field.module.css` `.control select`.
- `MAX_SNOOZE_DAYS` lives in the mock module (`api/mock/MockPriceWatcherApi.ts`); I duplicated it in `features/alerts/snooze.ts`. Suggest moving it to `domain/` (e.g. `domain/alerts.ts`) and importing from both.
- Watchlist makes one deal request per item (shortcut comment in code); a backend list endpoint with the verdict would be better at scale.
- Detail page doesn't show "Stale" (would need the schedule or a per-item health endpoint).
- Domain text quirk (U1, `domain/pricing.ts`): FAKE_DISCOUNT explanation can read "is 0% above the usual median" when the rounded diff is 0 (seen on item-3).
- Saving alert rules from the UI stores all five kinds (missing ones as disabled) — harmless, but the backend should accept it.
