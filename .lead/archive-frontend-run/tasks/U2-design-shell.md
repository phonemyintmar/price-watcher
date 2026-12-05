# U2 — Design system, app shell, navigation, routes

## Goal
Establish the visual identity and the navigable skeleton of the app so U3 and U4 can fill pages in parallel without touching shared files.

## Context
- Read .lead/research/frontend-setup.md and the U1 report in .lead/tasks/U1-foundation.md (API contract, data hooks, chosen router/chart libs), plus whatever docs/ files U1's /document-changes created.
- The user explicitly asked that the UI be designed using the frontend-design skill: invoke the Skill tool with skill "frontend-design:frontend-design" BEFORE designing, and follow its guidance (distinctive, intentional, not template-looking).
- App character: a personal, small-group tool for tracking Thai e-commerce prices (Lazada, Shopee, Shein). Data-dense but friendly; prices in THB (฿); English UI. Each platform needs a recognisable but tasteful identity marker (colour chip/label), not copied logos.

## Requirements
1. Design tokens + global styles (colour, type scale, spacing, radii, elevation, light theme at minimum; dark theme optional), fonts loaded appropriately. Decide styling approach (plain CSS/CSS modules or similar; no heavy UI kit unless strongly justified). Responsive down to phone width (users will check on phones).
2. Shared UI primitives that U3/U4 will reuse (keep to what pages clearly need): button, card/panel, badge/pill (incl. platform badge and status badge variants: ok/warn/error), price display (THB formatting incl. strikethrough original price), empty/loading/error states, dialog/confirm modal, simple form inputs (text, number, select, toggle), relative time display ("3h ago").
3. App shell: header/sidebar navigation with routes:
   - / → Watchlist (items list) [U3]
   - /items/:id → Item detail [U3]
   - /compare → Compare groups [U4]
   - /health → Health [U4] — nav shows a count badge of items needing attention (parser broken / dead / removed / stale) via the API
   - /settings → Platform sessions + schedule settings [U4]
   - 404 route.
   Each page lives in its own file under a pages folder with a minimal placeholder (title + "coming soon") so U3/U4 only replace their own page files and add their own components under per-feature folders.
4. A small, visible "Mock data" indicator when VITE_API_MODE=mock (with reset-mock-data action if U1 exposed one).
5. Remove the Vite template leftovers (counter, logos).

## Must not
- Do not implement the feature pages' content (U3/U4).
- Do not change the API contract or domain logic from U1 (if something is missing, report it).

## Done when
- typecheck, lint, test, build pass; a smoke test that the shell renders and nav routes resolve.
- Run the dev server via the preview tools if available (or `npm run dev` briefly) and confirm the shell renders without console errors.
- Write a short "UI conventions" note into the report: where primitives live, how to use tokens, folder layout for feature pages — U3/U4 will follow it.
- /document-changes has run.

## Worker report
(append below)

### U2 report (worker)

**Status:** done. In `frontend/`: `npm run typecheck` 0 errors; `npm run lint` (oxlint) exit 0, no warnings; `npm run test` 10 files / 103 tests passed (22 new); `npm run build` ok (285 kB JS / 91 kB gzip, 9 kB CSS, Archivo woff2 subsets). `dist/` removed afterwards. frontend-design skill invoked before designing; /document-changes ran.

**Visual verification:** the preview tool could not start its own server (another session's Vite on 5173 holds Vite's per-project lock), so I attached the Browser pane to that running server (same folder, so it served this code). Checked `/`, `/items/item-1`, `/settings`, 404 at desktop and 375px mobile, the confirm dialog and the mock-data dialog (cancelled; reset covered by a unit test). No console errors. Primitives were checked on a temporary scratch page, since removed.

**Design direction ("shelf ticket")**: retail price-label vernacular. Cool grey-green paper `#edf0ea`, navy stamp ink `#17203a`, sticker yellow `#ffd43b` reserved for deals + brand tag; status ok/warn/error/info tints; platform markers Lazada indigo `#2f2ab8`, Shopee orange `#c2401b`, Shein black. One family, Archivo variable (self-hosted, `@fontsource-variable/archivo`), using its width axis: wide 800 for wordmark/titles, condensed 800 for prices. Boldness spent in two places: the brand mark (a notched, hole-punched yellow shelf tag) and the `Price` deal sticker. Panels are flat with a 1px "ticket edge", only dialogs float. Desktop: top header nav; phones (<48rem): fixed bottom tab bar. Checked against the skill's "generic default" list: no cream/terracotta, no all-caps eyebrow labels, no mono data labels, no arrows on buttons, mixed radii by hierarchy.

**Files changed (frontend/)**
- Added `src/styles/tokens.css`, `src/styles/global.css` (font, tokens, reset, focus ring, `.visually-hidden`, reduced motion).
- Added `src/ui/`: `Button.tsx`, `Panel.tsx`, `Badge.tsx`, `Price.tsx`, `ItemImage.tsx`, `States.tsx`, `Dialog.tsx`, `Field.tsx`, `RelativeTime.tsx`, `PageHeader.tsx` (each with a `.module.css`, except RelativeTime), `format.ts`, `labels.ts`, `cx.ts`, `index.ts` (barrel), `ui.test.tsx`.
- Added `src/app/AppShell.tsx` + `.module.css` (header, nav with Health count, Mock data pill + reset dialog, `<Outlet>`).
- Added `src/pages/{Watchlist,ItemDetail,Compare,Health,Settings,NotFound}Page.tsx` (placeholders: PageHeader + "Coming soon").
- Added `src/App.test.tsx` (smoke: all 6 routes resolve, nav navigation + aria-current, Health count equals `needsAttention` count, mock reset after confirm).
- Modified `src/App.tsx` (routes under AppShell layout route), `src/main.tsx` (BrowserRouter, global.css), `src/test/setup.ts` (jsdom `<dialog>` showModal/close polyfill), `index.html` (title "Price Watcher", theme-color, viewport-fit=cover), `public/favicon.svg` (yellow tag), `package.json`/lock (+`@fontsource-variable/archivo`).
- Added `needsAttention()` to `src/domain/health.ts` (+ test): status != OK, excluding DEAD_LISTING with `removalDismissed`. Additive; no existing domain logic or API contract changed.
- Deleted template leftovers: `src/App.css`, `src/index.css`, `src/assets/` (hero.png, react.svg, vite.svg), `public/icons.svg`.

**Docs (/document-changes)**: created `docs/FRONTEND_UI.md` (design direction, styling approach, shell/routes table, folder conventions, gotchas); added it to the map in `docs/OVERVIEW.md`; appended the "needs attention" rule to the Health section of `docs/DOMAIN_RULES.md`. Not documented: individual primitive props (self-evident from the components/this report).

## UI conventions (for U3 / U4)

**Ownership — replace only your own page files; add components under your feature folders:**
- U3: `src/pages/WatchlistPage.tsx` (`/`), `src/pages/ItemDetailPage.tsx` (`/items/:id`); components in `src/features/items/`, `src/features/alerts/`.
- U4: `src/pages/ComparePage.tsx` (`/compare`), `src/pages/HealthPage.tsx` (`/health`), `src/pages/SettingsPage.tsx` (`/settings`); components in `src/features/compare/`, `src/features/health/`, `src/features/settings/`.
- Shared (do not edit; report needs instead): `src/App.tsx`, `src/app/`, `src/ui/`, `src/styles/`, `src/domain/`, `src/api/`. Keep each page's exported component name (`WatchlistPage`, ...) since `App.tsx` imports it. Feature folders don't exist yet; create them.

**Styling**: CSS Modules next to components (`Foo.module.css`, `import s from './Foo.module.css'`), values from tokens only. Join classes with `cx` from `ui`. Test by role/text (CSS modules aren't styled in Vitest).

**Tokens** (`src/styles/tokens.css`): colours `--paper --surface --surface-sunk --ink --ink-soft --ink-faint --line --line-strong --sticker --sticker-ink`; status `--ok/--ok-bg --warn/--warn-bg --error/--error-bg --info/--info-bg`; `--price-down` (green), `--price-up` (red) — also use these for chart lines/markers; platform `--lazada/-bg --shopee/-bg --shein/-bg`; type `--font --width-wide --width-condensed --text-xs..--text-4xl (12,14,16,18,21,24,36,48px) --leading --leading-tight`; spacing `--space-1..8` (4,8,12,16,24,32,48,64px); radii `--radius-sm 4 / -md 8 / -lg 14 / -pill`; elevation `--edge` (panels), `--overlay` (dialogs); `--focus-ring`, `--content-max`, `--bottom-nav-height`. Numbers are tabular by default.

**Primitives** (all from `src/ui/index.ts`: `import { Button, Price } from '../../ui'`):
- `Button` (`ui/Button.tsx`): native button props + `variant: 'primary'|'secondary'(default)|'ghost'|'danger'`, `size: 'sm'|'md'`, `busy` (disables + aria-busy). `LinkButton`: same look, react-router `Link` props (`to`).
- `Panel` (`ui/Panel.tsx`): `{ title?, actions?, className?, children }`; title renders an h2.
- `PageHeader` (`ui/PageHeader.tsx`): `{ title, back?: {to,label}, actions?, children (description) }`; the page's single h1.
- `Badge` (`ui/Badge.tsx`): `{ tone: 'neutral'|'ok'|'warn'|'error'|'info'|'deal', children }`; `PlatformBadge { platform }`; `HealthBadge { status: HealthStatus }` (OK→ok, STALE→warn, PARSER_BROKEN/DEAD_LISTING→error). Suggested deal verdict tones: REAL_DEAL→deal, FAKE_DISCOUNT→error, PRICIER_THAN_USUAL→warn, NORMAL/INSUFFICIENT_DATA→neutral (U3 owns that mapping).
- `Price` (`ui/Price.tsx`): `{ price: number|null, original?: number|null, size?: 'sm'|'md'|'lg', deal?: boolean }`; strikethrough `original` + "−N%" when higher; `deal` adds the yellow sticker; null → "No price yet". For plain text use `formatThb` from `domain/pricing`.
- `ItemImage` (`ui/ItemImage.tsx`): `{ src: string|null, title, platform, size?: px (56) }`; decorative (alt=""), initials fallback tinted per platform.
- States (`ui/States.tsx`): `Loading { label? }`, `EmptyState { title, children?, action? }`, `ErrorState { error, onRetry? }`, `Loaded { query: QueryState<T>, children: (data) => ReactNode }` — use with `useApiQuery`.
- Dialogs (`ui/Dialog.tsx`): `Dialog { open, title, onClose, actions?, children? }` (native `<dialog>`, Esc → onClose); `ConfirmDialog { open, title, children?, confirmLabel, danger?, onConfirm: () => unknown, onClose }` — awaits onConfirm, closes on success, shows the error and stays open on failure.
- Fields (`ui/Field.tsx`): `TextField`, `NumberField` (+ `prefix`, e.g. "฿"; value stays the native string), `TextAreaField`, `SelectField` (pass `<option>` children) — all take `label`, `hint?`, `error?` plus native props (id/aria wiring done for you). `Toggle { label, description?, checked, onChange(checked), disabled? }` (checkbox, role="switch").
- `RelativeTime` (`ui/RelativeTime.tsx`): `{ value: string|null, fallback? = 'Never' }` → `<time>` "3h ago"/"in 2d", exact time on hover. Pure `formatRelative(iso, now?)` and `errorMessage(error)` (network-failure hint) in `ui/format.ts`.
- `labels.ts`: `PLATFORM_LABEL`, `HEALTH_LABEL`; add shared enum labels here (shared file: coordinate).

**Layout notes**: the shell's `<main>` is max 70rem, left-aligned content, padded; pages lay out their own grids. On phones content has bottom padding for the tab bar. The shell refetches health on every navigation; pages that fix items needn't notify it. Mock reset remounts the page, so pages need no reset handling.

**Deviations / notes**
- Lazy route loading not added (YAGNI); consider `React.lazy` for the item detail page if Recharts makes the bundle heavy on phones.
- No dark theme (optional in brief).
- Health count refreshes on navigation, not live after an in-page "check now".
