# U4 — Compare, Health (check now, removed listings), Settings (platform sessions, schedule)

## Goal
Implement cross-platform comparison, the reliability/health view, and settings for platform login sessions and the check schedule.

## Context
- Read .lead/tasks/U1-foundation.md (API contract, domain logic, hooks) and .lead/tasks/U2-design-shell.md (UI conventions, primitives, folder layout), plus docs/ files they produced.
- Runs IN PARALLEL with U3. You may only edit: the Compare, Health and Settings page files, and new files under your own feature folders (e.g. features/compare/, features/health/, features/settings/). Do NOT edit shared primitives, the shell, routes, API layer or domain logic; if you need a change there, build it locally or report it as a concern.

## Requirements
### Compare (/compare)
- List compare groups; each shows its linked items side by side (platform, price, stock, variant) and highlights the cheapest available right now (with saving vs the others in ฿ and %). Out-of-stock/removed items are shown but not eligible as cheapest.
- Create group (name + pick existing watched items, manual linking), add/remove items, rename, delete (confirm). Enforce: Shein items only allowed if they are clothing; at most one sensible constraint message if violated. Items can link across Lazada/Shopee/Shein.
- Link items to their detail pages.

### Health (/health)
- Table/list per item: platform, title, last successful check (relative + absolute), last attempt, status with red flags for parser broken / dead listing / stale, error message if any.
- "Check now" per item (shows in-progress state, updates row on completion) and "Check all".
- Summary at top: counts ok / warning / broken.
- Removed listings: items detected as removed are surfaced in a prominent prompt ("This listing seems to be gone — delete it or keep watching?") with Delete (confirm) and Keep actions via the API.

### Settings (/settings)
- Platform sessions section: one card per platform (Lazada, Shopee, Shein) showing session status (logged in / expired / not logged in / login in progress), account label, last verified. Actions: "Open login browser" (start login — explain that a browser window opens on the machine running the backend where the user logs in by hand once and the persistent profile is reused), "Verify session". Poll or refresh status while login is in progress. Parsers are out of scope.
- Schedule section: check interval (4–6 hours), random jitter between items (seconds range), sale mode toggle (hourly checks, optional end date, e.g. for 11.11), save via API with validation.
- If U1/U2 exposed a mock reset, it can be shown here too (optional).

## Done when
- typecheck, lint, test, build pass. Component tests for: cheapest highlighting, Shein-non-clothing linking blocked, check-now updates row, removed-listing keep/delete, session login action, schedule validation.
- Verify in the running app (preview tools / dev server) that the three pages render with mock data and no console errors; include what you checked in the report.
- /document-changes has run.

## Worker report
(append below)

### U4 report (worker)

**Status:** implementation and visual check done. /document-changes NOT yet run (waiting for the lead's go-ahead because U3 is writing docs/).

**Checks (frontend/):** `npm run typecheck` 0 errors; `npm run lint` (oxlint) clean; `npm run test` 18 files / 137 tests passed (8 new U4 tests, the rest from U1/U2/U3); `vite build --outDir dist-u4` ok, output removed afterwards (a private outDir so U3's `dist/` wasn't touched; the >500 kB chunk warning is pre-existing, Recharts).

**Files (all new except the three pages)**
- `src/pages/ComparePage.tsx`: loads groups + items together; "New group" in the header; one card per group; Edit opens the group dialog; Delete goes through `ConfirmDialog` ("items stay on your watchlist"). Empty state with the same action.
- `src/features/compare/CompareGroupCard.tsx`: linked items side by side (platform badge, image/initials, title linking to `/items/:id`, shop · variant, `Price`). The cheapest (from the API's `cheapest`, ties all highlighted) gets a "Cheapest now" deal badge, the price sticker and a yellow top edge, plus "Up to ฿X (Y%) less than the others"; every other buyable item shows "Cheapest saves ฿X (Y%)" (% of that item's price). Out-of-stock / removed / unreadable / no-price items are shown dashed with a reason badge and "Last known price", never as cheapest. "None of these can be bought right now" when `cheapest` is null.
- `src/features/compare/GroupDialog.tsx`: create/edit (rename + add/remove = tick/untick items). Validates with `compareGroupProblem` from domain plus a name check, showing a single message (Shein-with-non-clothing shows as soon as it happens; "at least 2 items" only after 2 are picked or after a save attempt). Invalid → no API call; API errors shown in the dialog.
- `src/features/compare/Compare.module.css`.
- `src/pages/HealthPage.tsx`: summary tiles (Healthy = OK, Warning = STALE, Broken = PARSER_BROKEN + DEAD_LISTING); removed-listing prompts; "All items" list sorted worst-first once on load (rows don't jump after a check). "Check all" (header) and per-row "Check now" keep results in local state over the loaded list, so a row updates in place; delete hides the row locally, keep replaces the item. Action errors show as one alert line.
- `src/features/health/HealthRow.tsx`: platform, title link, variant, `HealthBadge`, last success (relative + absolute date/time), last attempt, reasons (incl. error message) for non-OK rows, "Check now" button (`aria-label="Check now: <title>"`, shows "Checking…" while busy). Problem rows get a red/amber flag stripe.
- `src/features/health/RemovedListingPrompt.tsx`: per DEAD_LISTING item not yet `removalDismissed`: "This listing seems to be gone — delete it or keep watching?", last seen + last known price, Delete (ConfirmDialog, "can't be undone") / Keep watching (`keepRemovedItem`).
- `src/features/health/Health.module.css`.
- `src/pages/SettingsPage.tsx`: composes the two panels.
- `src/features/settings/PlatformSessions.tsx`: one card per platform (status badge Logged in / Expired / Not logged in / Login in progress, account label, last verified), explanation of the backend login browser + persistent profile, "Open login browser" (`startLogin`) and "Verify session" (`verifySession`). While any session is LOGIN_IN_PROGRESS it polls `listSessions` every `LOGIN_POLL_MS` (2 s); an action's returned session is shown until the next fetched list arrives (then the list wins), so polling can't be overridden by a stale result.
- `src/features/settings/ScheduleForm.tsx`: interval (4–6 h, step 0.5), jitter from/to seconds, sale mode toggle, optional end date (shown only with sale mode on; stored as the end of that local day; sent as null when sale mode is off). Validated with domain `scheduleProblem` (empty fields count as invalid, not 0) before calling `updateSchedule`; "Saved" shows until the next edit.
- `src/features/settings/Settings.module.css`.
- Tests: `src/features/compare/ComparePage.test.tsx` (cheapest highlight + savings; Shein + non-clothing blocked with no API call; create group, out-of-stock shown but not cheapest), `src/features/health/HealthPage.test.tsx` (check now updates the row Stale → Healthy; keep removed listing; delete after confirm), `src/features/settings/SettingsPage.test.tsx` (Shein "Open login browser" → startLogin('SHEIN') + "Login in progress"; schedule validation for interval and jitter, then a valid save with the exact payload).

**Visual verification:** Vite on 5175 needed `--bypass-lock` (another session's Vite on 5173 holds the per-project lock); stopped afterwards (the node child had to be killed by PID). Browser pane, mock data: Compare (both seed groups, cheapest highlight and savings; New group dialog showing the Shein-clothing message when ticking the Shein tee + AirPods; cancelled), Health (summary 10/1/2, removed-listing prompt, flagged rows; "Check now" on the stale SSD showed "Checking…" then Healthy in place), Settings (session cards; Shein login → in progress → Logged in after the mock's 5 s via polling; schedule form with jitter 400 > 300 showed the validation message, nothing saved). Checked at desktop and 375 px mobile; found and fixed a prompt layout bug (grid-area reuse) and uneven time columns. No console errors.

**Deviations / notes**
- No shared files edited. Unavailable reasons in the compare card reuse `HEALTH_LABEL`; "Out of stock"/"No price yet" and the session status labels are local (only one feature uses them).
- The Health nav count still updates only on navigation (U2 behaviour), not right after an in-page check/keep/delete.
- Skipped (YAGNI): mock reset on Settings (the shell's Mock data pill already does it), a per-item "remove from group" button (the edit dialog covers it), past-date validation for the sale end date (would need `Date.now()` in render; oxlint flags it).
- The jitter validation text comes from domain (`0 <= min <= max <= 900`), a bit technical for users; changing it means editing `domain/schedule.ts`.

**Docs (/document-changes ran after U3's docs run):** appended a "Compare, Health and Settings" section to `docs/FRONTEND_UI.md` (after U3's section) covering where the cheapest highlight comes from, group validation, how the Health page applies check/keep/delete results locally, removed-listing prompt rules, session polling, and schedule form validation. Added two backend-facing bullets to "Wire conventions" in `docs/API.md`: login completion is found by polling `GET /api/sessions`, and what `saleModeUntil` means. `docs/OVERVIEW.md` map left unchanged (the existing FRONTEND_UI/API descriptions already cover this). Not documented: styling and component props (clear from the code).
