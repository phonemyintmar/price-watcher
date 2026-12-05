# Project Overview

Price Watcher tracks product prices on Thai Lazada (lazada.co.th), Shopee (shopee.co.th) and Shein
(Thailand; clothing only, watched per size/variant) for a small group of people. Prices are in THB.

- `frontend/` — Vite + React 19 + TypeScript SPA. Talks to the backend only through an abstract API
  contract, which currently runs against an in-browser mock.
- `backend/` — Spring Boot 4.2 / Java 25 on PostgreSQL. Serves every REST endpoint the frontend uses, with the
  scraper and platform login sessions mocked (see CHECK_PIPELINE.md), plus scheduled checks, alerts and a daily summary (ALERTS.md),
  and a Telegram bot on the same watchlist (TELEGRAM.md; off until a real BotFather token is configured). See BACKEND.md and DATABASE.md.

Individual aspects are documented in their own files in this directory, listed below.

## Documentation map

API.md           # Frontend API layer (contract, mock vs http switch), the REST endpoints the backend must serve, backend error/CORS handling and JSON wire format
DOMAIN_RULES.md  # Price/deal/health/compare rules and their thresholds; the backend must reproduce them
BACKEND.md       # Backend layout, running locally (local profile, JDK 25), price-watcher.* config, how tests reach the DB
DATABASE.md      # Postgres schema: hand-applied DDL file, Hibernate validate, tables, constraints and cascades
CHECK_PIPELINE.md # Backend: link → platform → scrape flow, check status transitions, ItemCheckedEvent alert hook, platform login sessions, mock scraper/session manager and what must replace them
ALERTS.md        # Backend alert engine (rule semantics, transition dedup, silencing, after-commit Notifier), scheduled checks and the daily summary
TELEGRAM.md      # Telegram bot: plugging in the BotFather token + chat allow-list, long-poll loop and offset, commands, Telegram notifier
FRONTEND_UI.md   # Design tokens and styling approach, app shell and routes, shared UI primitives, page/feature folder conventions, page data flows

## Frontend tooling

- Scripts in `frontend/`: `npm run dev | build | lint | typecheck | test`. `typecheck` is `tsc -b` (strict),
  `test` is Vitest (jsdom, Testing Library; setup in `src/test/setup.ts`, which clears localStorage after each test).
- Lint is Oxlint, not ESLint; its React hooks rules (`exhaustive-deps`, `set-state-in-effect`) are active.
- Main libraries: `react-router` (routes, see FRONTEND_UI.md) and `recharts` (the item price chart,
  lazy-loaded so it stays out of the main bundle). `frontend/README.md` covers setup, scripts and env vars.
- Env vars are documented in `frontend/.env.example` (`VITE_API_MODE`, `VITE_API_BASE_URL`, `API_PROXY_TARGET`).
