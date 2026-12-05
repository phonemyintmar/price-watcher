# Final review (frontend/src)
Checks run: tsc -b clean; oxlint clean; vitest 18 files / 142 tests pass. No dist*, verify folders or scratch files in frontend/. backend/ holds only the untouched Spring Initializr skeleton.

AC1 PASS - App.tsx routes (/, items/:id, compare, health, settings, *), AppShell nav + mobile bottom bar, NotFoundPage, "Shelf ticket" design in docs.
AC2 PASS - AddItemDialog (Shein size required, unsupported URL rejected via platform.ts), ConfirmDialog delete.
AC3 PASS - PriceChart.tsx ReferenceLine (target) + ReferenceDot (all-time/30d low).
AC4 PASS - pricing.ts assessDeal (30d median, FAKE_DISCOUNT), Deal.tsx.
AC5 PASS - AlertRulesPanel, 5 kinds, saveAlertRules/PUT.
AC6 PASS - SnoozePanel, ItemFlags badges (Muted / Snoozed until) on watchlist + detail.
AC7 PASS - compare.ts (Shein clothing-only, cheapest), GroupDialog, CompareGroupCard.
AC8 PASS - HealthRow "Check now", HealthPage "Check all", health.ts statuses.
AC9 PASS - RemovedListingPrompt, keep/delete.
AC10 PASS - PlatformSessions (login/verify, polling).
AC11 PASS - schedule.ts scheduleProblem, ScheduleForm.
AC12 PASS - abstract PriceWatcherApi, Mock + Http, createApi via VITE_API_MODE; endpoints table in endpoints.ts and docs/API.md.
AC13 PASS - domain tests, API tests, page-flow tests.
AC14 PASS (minor nit) - API.md endpoint table matches endpoints.ts and HttpPriceWatcherApi 1:1 (27 routes); DOMAIN_RULES matches pricing/health/schedule.

Problems
1. frontend/src/app/AppShell.tsx:4 imports MockPriceWatcherApi directly (instanceof for the "Mock data" pill and reset()). Violates "UI depends only on the contract"; documented in FRONTEND_UI.md, but a contract-level flag would be cleaner.
2. frontend/README.md is still the unmodified Vite template text (stale, no project info).
3. docs/OVERVIEW.md says "Libraries installed for later pages: react-router and recharts" - stale, both are used now.
4. frontend/src/api/mock/MockPriceWatcherApi.ts:83 console.warn on localStorage failure - intentional, not debug leftover.
No TODO/FIXME/debugger found.
