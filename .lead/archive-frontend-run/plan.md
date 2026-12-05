# Price Watcher — Lead plan

## Goal
Build the frontend (React app in `frontend/`) for a small-group price watcher tracking Thai Lazada, Shopee and Shein listings. Backend (Spring Boot, Playwright fetcher, Telegram bot, scheduler) comes later; frontend talks to a typed API layer that is mocked for now. Only the "platform session / login" part of fetching is surfaced now; parsers are held.

## Acceptance criteria (draft)
AC1  App shell: navigation between Dashboard/Items list, Item detail, Compare, Health, Sessions/Settings; routing works; distinctive design (frontend-design skill).
AC2  Items: list watched items (platform, title, current price THB, target, stock, status); add item by URL (platform auto-detected from lazada.co.th / shopee.co.th / shein (th)); Shein items require a size/variant selection; delete item.
AC3  Item page: price history chart with target line, marker for all-time low and 30-day low.
AC4  "Is this a real deal?" badge: today's price vs 30-day median (real deal / normal / inflated "fake discount" states with explanation).
AC5  Alert rules per item, multiple simultaneously: at/below target, % drop (configurable %), all-time low, back in stock, price went up. Enable/disable each; persisted via API layer.
AC6  Snooze/mute item for X days (shows until-date, can unmute).
AC7  Compare: manually link same product across Lazada/Shopee/Shein (Shein only for clothing), show cheapest right now; unlink/edit groups.
AC8  Health view: last successful check per item, red flags for parser broken / dead listing / stale; "Check now" button per item (and optionally all).
AC9  Removed listing detection: items flagged removed surface a prompt asking to delete or keep.
AC10 Platform sessions: page showing per-platform login session status (Lazada/Shopee/Shein) with action to start/refresh login (calls backend endpoint; mocked now). Parsers NOT implemented.
AC11 Schedule settings display/edit: interval 4–6h, sale-mode hourly toggle (frontend only, API stub).
AC12 Typed API client with mock implementation (seeded realistic data, THB) swappable for real Spring Boot backend via config.
AC13 Build, lint, type-check and tests pass; docs/ updated via /document-changes per unit.

## Scope
In: frontend only. Out: real scraping, Spring Boot, Telegram, cron execution.

## Docs state
docs/ empty. Not a git repo. frontend: Vite 8 + React 19 + TS 7, oxlint, npm; no router/chart/test libs. frontend/CLAUDE.md = YAGNI (user override: abstract API layer wanted).

## Decisions (user)
- Mock API + seed data; abstract API classes swappable to real Spring Boot API (backend work starts right after).
- Sessions: UI page only (Playwright lives in backend later).
- English UI, THB.

## Units / status
- U1 foundation — DONE (81 tests; docs: OVERVIEW.md, API.md, DOMAIN_RULES.md; react-router 8, recharts 3, vitest; enums UPPER_CASE; images null → placeholder needed)
- U2 design system + shell — DONE ("shelf ticket" design; 103 tests; docs: FRONTEND_UI.md, OVERVIEW.md map, DOMAIN_RULES.md needsAttention). Known: Health nav count refreshes on navigation only.
- U3 Items list/add/delete + Item detail — DONE (docs: FRONTEND_UI.md section, OVERVIEW map)
- U4 Compare + Health + Settings — DONE (docs: FRONTEND_UI.md section, API.md wire conventions)
- U5 polish of shared files (health count refresh, friendly jitter msg, SelectField width, MAX_SNOOZE_DAYS to domain, "0% above" text, batch deals endpoint, stale on detail) — DONE (+ final-review fixes: shell no longer imports mock, README, OVERVIEW)

## Final verification — PASS
typecheck/lint/test (143)/build green (lead-run). Independent review: AC1–AC14 pass (.lead/research/final-review.md).
