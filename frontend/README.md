# Price Watcher frontend

React app for Price Watcher, which tracks prices on Thai Lazada, Shopee and Shein (THB). It has
a watchlist with deal verdicts, item detail with price history and alert rules, compare groups, a
health page for failing checks, and settings for platform logins and the check schedule.

Vite + React 19 + TypeScript. It talks to the backend only through an abstract API contract, which
runs against an in-browser mock (default) or the Spring Boot backend over HTTP.

## Scripts

```bash
npm install
npm run dev        # dev server on http://localhost:5173
npm run build      # typecheck, then production build into dist/
npm run test       # Vitest (jsdom, Testing Library)
npm run typecheck  # tsc -b, strict
npm run lint       # Oxlint
```

## Configuration

Copy `.env.example` to `.env.local` and adjust:

| Variable | Meaning |
|---|---|
| `VITE_API_MODE` | `mock` (default): sample data stored in this browser's localStorage. `http`: the real backend. |
| `VITE_API_BASE_URL` | http mode only. Backend origin; empty means same origin. |
| `API_PROXY_TARGET` | Dev server only. Where `npm run dev` proxies `/api` (default `http://localhost:8080`, the Spring Boot backend). |

For local work against the backend, set `VITE_API_MODE=http`, leave `VITE_API_BASE_URL` empty, and
run the backend on :8080. The dev proxy forwards `/api`, so no CORS setup is needed.

## Documentation

See [`../docs/`](../docs/OVERVIEW.md). Start with `OVERVIEW.md`; `API.md` lists the REST endpoints
the backend must serve.
