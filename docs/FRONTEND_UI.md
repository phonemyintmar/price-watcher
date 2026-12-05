# Frontend UI: design system, shell and routes

How the React app is put together visually and structurally. Data access is in API.md.

## Design direction

"Shelf ticket": the vernacular of retail price labels. Cool grey-green paper (`--paper`), navy stamp
ink (`--ink`) for text and primary actions, and sticker yellow (`--sticker`) reserved for deals and the
brand tag. One typeface, Archivo (variable, self-hosted via `@fontsource-variable/archivo`), whose
width axis carries the personality: wide for the wordmark and page titles (`--width-wide`), condensed
heavy for prices and counts (`--width-condensed`). The ฿ sign and Thai product titles are not in
Archivo; they fall back to Leelawadee UI / Noto Sans Thai / system fonts by design.

Keep the boldness in two places, the brand tag and the `Price` sticker. Everything else stays quiet:
panels are flat with a one-pixel "ticket edge" (`--edge`), only dialogs float (`--overlay`), and the
only ambient motion is the swinging tag in `Loading`.

## Styling approach

- Plain CSS. Tokens (colour, type scale, spacing, radii, elevation) are CSS variables in
  `frontend/src/styles/tokens.css`; `styles/global.css` loads the font, tokens, a small reset, the
  focus ring and the `.visually-hidden` utility, and is imported once in `main.tsx`.
- Components use CSS Modules (`Foo.module.css` next to `Foo.tsx`), so class names never collide
  between features. Use tokens (`var(--space-4)`), never hard-coded colours or sizes.
- Light theme only (`color-scheme: light`). Responsive: at < 48rem the main nav becomes a fixed bottom
  tab bar (pages get extra bottom padding for it); at < 40rem page titles shrink and header actions stack.
- In Vitest, CSS Modules resolve to hashed-looking class names but no styles are applied; test by
  role/text, not class.

## Shell and routes

`main.tsx` wraps `<App>` in `BrowserRouter` and `ApiProvider`. `App.tsx` holds every route under one
layout route, `app/AppShell.tsx` (header, nav, `<Outlet>`):

| Path | Page file | Owner |
|---|---|---|
| `/` | `pages/WatchlistPage.tsx` | items |
| `/items/:id` | `pages/ItemDetailPage.tsx` | items, alerts |
| `/compare` | `pages/ComparePage.tsx` | compare |
| `/health` | `pages/HealthPage.tsx` | health |
| `/settings` | `pages/SettingsPage.tsx` | settings |
| `*` | `pages/NotFoundPage.tsx` | shell |

- The Health nav link shows a count of `listHealth()` entries that `needsAttention` (see
  DOMAIN_RULES.md). The shell refetches it on every route change, and whenever a page calls the
  function from `useHealthChanged()` (`api/hooks.ts`). The shell provides that function through
  `HealthChangedContext` around `<Outlet>` (it is the count query's `reload`, kept stable by
  `useApiQuery`); outside the shell, e.g. in page tests, it is a no-op. Call it after any mutation that
  can change an item's health: Check now / Check all, keep or delete a removed listing, add or delete an
  item. A new mutation that changes health but doesn't call it leaves the count stale until navigation.
- In mock mode the header shows a "Mock data" pill. The shell detects mock mode by the presence of the
  contract's optional `reset()` (see API.md, Mock backend), so it never imports the mock class. Confirming
  its dialog calls `reset()` and bumps a `key` on `<main>`, which remounts the current page so its
  `useApiQuery` calls refetch the seed; no full page reload.

## Folder layout and conventions

```
src/styles/     tokens.css, global.css
src/ui/         shared primitives, imported via the barrel: import { Button, Price } from '../ui'
src/app/        the shell (header, nav, mock-data control)
src/pages/      one file per route; a page composes feature components
src/features/<feature>/   components only one feature uses (items, alerts, compare, health, settings)
```

- A component used by two or more features belongs in `src/ui/`; otherwise it stays in its feature folder.
- Each page renders exactly one `<h1>` via `PageHeader`.
- Read data with `useApiQuery` and render it through `<Loaded query={...}>{(data) => ...}</Loaded>`,
  which handles first load, errors with retry, and keeps old data visible while reloading.
- Destructive actions go through `ConfirmDialog`: it awaits `onConfirm`, closes on success, and on
  failure stays open showing the error, so a failed delete is never silent.
- Labels for enums live in `ui/labels.ts` (`PLATFORM_LABEL`, `HEALTH_LABEL`); add more there rather
  than inlining UPPER_CASE values in JSX.

## Gotchas

- `Dialog` is the native `<dialog>` driven by the `open` prop. Esc is intercepted (`cancel` is
  prevented) and turned into `onClose`, so the prop stays the source of truth. jsdom has no
  `showModal`/`close`; `src/test/setup.ts` polyfills them by toggling the `open` attribute.
- `RelativeTime` computes "3h ago" at render and does not tick.
- `ItemImage` falls back to platform-tinted initials when `imageUrl` is null (every seed item) or the
  image fails to load.

## Watchlist and item detail (`features/items`, `features/alerts`)

- **Watchlist data**: the page reads `listHealth()`, not `listItems()`, because each entry embeds the
  full item plus its health status (the "Stale" flag needs the schedule, which only the API applies).
  In parallel it reads `listDealAssessments()` (one request for every verdict) and matches them by
  `itemId`; if that call fails the list still renders, just without verdict pills.
- **Item detail state**: the item is fetched once, via `getItemHealth(id)`; target edits, snooze, mute and unmute replace it with
  the `WatchedItem` the mutation returns instead of refetching. Those endpoints must therefore return
  the full updated item (as API.md specifies). Alert rules and history/deal have their own queries.
- **Health on the detail page** (incl. "Stale") is the status from that same `getItemHealth` call, so it
  matches the Health page. It is not re-derived after mutations: target, snooze and mute can't change health.
- **Chart**: `PriceChart` is loaded with `React.lazy` from `ItemDetailPage`, keeping Recharts (~420 kB)
  out of the main bundle. The all-time and 30-day lows come from the `DealAssessment`, not from the
  history in the selected range, so a low outside the range has no dot but is still in the legend.
  Out-of-stock spans are shaded from the first sold-out point to the next in-stock point.
- **Alert rules editor** adds a disabled row for every kind the item has no rule for, so all five kinds
  can be switched on, and saves the whole list. After the first save from the UI the stored list
  therefore always contains all five kinds (disabled ones included).
- **Snooze**: an item counts as snoozed only while `snoozedUntil` is in the future (`activeSnooze` in
  `features/alerts/snooze.ts`); an expired value is ignored, not cleared. `muted` wins over snooze in the
  UI. The 1-365 day limit is `MAX_SNOOZE_DAYS` from `domain/alerts.ts`, shared with the mock API.

## Compare, Health and Settings (`features/compare`, `features/health`, `features/settings`)

- **Cheapest highlight** comes from the API's `cheapest` field, not from the client. The card separately
  labels why an item can't win (removed, can't read page, out of stock, no price) with logic that mirrors
  `cheapestInGroup` (DOMAIN_RULES.md); change both together. Savings are shown as the difference to the
  cheapest price, with the % taken of the pricier item's price.
- **Group dialog** validates with `compareGroupProblem` before calling the API (the Shein-clothing message
  appears as soon as the offending items are ticked); the API still rejects invalid groups with 400 and the
  dialog shows that error. Rename and link/unlink are the same save (a PUT with the new name and `itemIds`).
- **Health page state**: `listHealth()` is fetched once and sorted worst-first on load. "Check now",
  "Check all" and "Keep watching" overlay their returned `ItemHealth`/`WatchedItem` on that list by item
  id, and a delete hides the row locally, so nothing refetches and rows don't jump. Those endpoints must
  therefore return the full updated objects. Each of these actions also calls `useHealthChanged()` so the
  nav count updates immediately (see Shell and routes).
- **Removed listings**: a `DEAD_LISTING` item gets the "delete or keep watching?" prompt only while
  `removalDismissed` is false. Keeping it removes the prompt but the row stays (still flagged, still
  counted as Broken in the summary); deleting goes through `ConfirmDialog` because history and rules go too.
- **Platform sessions**: an action's returned session is shown only until the next `listSessions` result
  arrives (it is tied to the list it was made against), so polling always wins over a stale action result.
  Polling runs only while some session is `LOGIN_IN_PROGRESS` (contract in API.md).
- **Schedule form** keeps inputs as strings and treats an empty field as invalid rather than 0, then
  validates with `scheduleProblem` before saving. The sale-mode end date input is only shown, and only
  sent, while sale mode is on.
