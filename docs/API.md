# API layer

The frontend never calls `fetch` from UI code. Everything goes through one abstract class, so the
in-browser mock can be swapped for the Spring Boot backend by configuration alone.

```
UI component ── useApi() / useApiQuery() ──▶ PriceWatcherApi (abstract, src/api/PriceWatcherApi.ts)
                                                 ├─ MockPriceWatcherApi  (src/api/mock/)   VITE_API_MODE=mock (default)
                                                 └─ HttpPriceWatcherApi  (src/api/)        VITE_API_MODE=http
```

## Selecting the implementation

- `createApi()` (`src/api/createApi.ts`) is the only place that reads `VITE_API_MODE`; an unknown value
  throws at startup rather than silently falling back.
- `<ApiProvider>` (wrapped around `<App>` in `main.tsx`) builds the instance once; tests pass `api={...}`.
- Pages use `useApi()` for mutations and `useApiQuery(load, deps)` for reads. `useApiQuery` derives
  `loading` from which request a result belongs to, keeps the previous `data` while re-loading, and
  ignores responses that arrive after `deps` changed. There is no cross-component cache — call `reload()`
  after a mutation. The one shared piece of data, the shell's Health nav count, is refreshed through
  `useHealthChanged()` (see FRONTEND_UI.md, Shell and routes).
- http mode: `VITE_API_BASE_URL` empty means same origin. In `npm run dev`, Vite proxies `/api` to
  `API_PROXY_TARGET` (default `http://localhost:8080`), so no CORS setup is needed locally.

## Wire conventions (backend must follow)

- JSON in and out. Types are in `frontend/src/domain/types.ts` and `src/api/PriceWatcherApi.ts`.
- Enum-like values are UPPER_CASE (Java enum names): `LAZADA`, `REMOVED`, `LOGIN_IN_PROGRESS`, `PERCENT_DROP`...
- Timestamps are ISO-8601 strings (Java `Instant`); prices are plain numbers in baht.
- Alert rules are a discriminated union on `kind`; the whole list is replaced on PUT, and several rules of
  the same kind (e.g. two `PERCENT_DROP` thresholds) are allowed.
- Compare group responses embed `cheapest: { price, itemIds[] } | null` (ties list every id); link/unlink
  is a PUT with the new `itemIds`. Deleting an item must also remove it from every group.
- Health responses embed the full `item`, so the health page needs one call. `GET /api/items/{id}/health`
  is the same entry for one item; the item detail page loads the item through it (to show "Stale"), so it
  must classify exactly like `GET /api/health`.
- `GET /api/items/{id}/deal` returns the verdict and a human `explanation`; see DOMAIN_RULES.md for the rules.
  `GET /api/deals` returns one assessment per watched item (matched by `itemId`, order irrelevant) so the
  watchlist needs one request, not one per item; an item missing from it just shows no verdict pill.
- Errors: non-2xx with JSON `detail` (Spring ProblemDetail) or `message`. The client turns these into
  `ApiError(status, message)`; network failures become status `0`. Status meaning: 400 invalid input,
  404 unknown id, 409 conflict (duplicate item, keeping a listing that is not removed), 502 the product page
  could not be loaded (preview/add only; checks report it in the item's health instead).
- Login completion is discovered by polling: while any session is `LOGIN_IN_PROGRESS`, the Settings page
  calls `GET /api/sessions` every 2 s, so that endpoint must itself report the move to `LOGGED_IN` (or a
  failure status) once the user finishes in the backend's browser; no push channel is expected.
- `saleModeUntil` sent by the Settings page is the **end of the chosen day in the browser's time zone**
  (23:59:59 local, as an ISO instant), and is `null` whenever `saleMode` is false.

## REST endpoints

The single source of truth for paths is `frontend/src/api/endpoints.ts`; keep this table in sync.

| Method | Path | Body / query | Returns | Contract method |
|---|---|---|---|---|
| GET | /api/items | | WatchedItem[] | listItems |
| POST | /api/items | NewItemInput `{url, variant?, targetPrice?, notes?}` | WatchedItem | addItem |
| POST | /api/items/preview | `{url}` | UrlPreview | previewUrl |
| POST | /api/items/check | | ItemHealth[] | checkAllNow |
| GET | /api/items/{id} | | WatchedItem | getItem |
| PATCH | /api/items/{id} | ItemUpdate `{targetPrice?, notes?}` | WatchedItem | updateItem |
| DELETE | /api/items/{id} | | 204 | deleteItem |
| GET | /api/items/{id}/history | `?from=&to=` (ISO, optional) | PricePoint[] | getPriceHistory |
| GET | /api/items/{id}/deal | | DealAssessment | getDealAssessment |
| GET | /api/items/{id}/health | | ItemHealth | getItemHealth |
| GET | /api/items/{id}/alert-rules | | AlertRule[] | getAlertRules |
| PUT | /api/items/{id}/alert-rules | AlertRule[] | AlertRule[] | saveAlertRules |
| POST | /api/items/{id}/snooze | `{days}` (1-365) | WatchedItem | snoozeItem |
| POST | /api/items/{id}/mute | | WatchedItem | muteItem |
| POST | /api/items/{id}/unmute | | WatchedItem (clears mute and snooze) | unmuteItem |
| POST | /api/items/{id}/check | | ItemHealth | checkItemNow |
| POST | /api/items/{id}/keep | | WatchedItem (`removalDismissed=true`) | keepRemovedItem |
| GET | /api/compare-groups | | CompareGroupView[] | listCompareGroups |
| POST | /api/compare-groups | `{name, itemIds}` | CompareGroupView | createCompareGroup |
| PUT | /api/compare-groups/{id} | `{name, itemIds}` | CompareGroupView | updateCompareGroup |
| DELETE | /api/compare-groups/{id} | | 204 | deleteCompareGroup |
| GET | /api/deals | | DealAssessment[] (one per item) | listDealAssessments |
| GET | /api/health | | ItemHealth[] | listHealth |
| GET | /api/sessions | | PlatformSession[] | listSessions |
| POST | /api/sessions/{platform}/login | | PlatformSession | startLogin |
| POST | /api/sessions/{platform}/verify | | PlatformSession | verifySession |
| GET | /api/settings/schedule | | ScheduleSettings | getSchedule |
| PUT | /api/settings/schedule | ScheduleSettings | ScheduleSettings | updateSchedule |

Removed listings: "keep" is `POST /keep`; "delete" is the normal `DELETE /api/items/{id}`.

## Mock backend

`MockPriceWatcherApi` behaves like the backend so pages can be built and tested without it.

- Data lives in localStorage under `price-watcher:mock-db` (versioned; corrupt or old-version data is
  replaced by the seed). `reset()` restores the seed; it is an optional member of the abstract
  `PriceWatcherApi` that only the mock implements, so UI code can offer it (and know it is on mock
  data) without importing the mock class. Nothing outside `src/api/` (tests aside) should import
  `MockPriceWatcherApi`; `createApi()` is the only place that constructs it. Every call waits `latencyMs` (default 250) and
  returns deep copies, so UI code cannot mutate the stored data by accident.
- The seed (`src/api/mock/seed.ts`) is deterministic and relative to the current time: 13 items with
  121 daily price points each, dips on double-day sales (9.9, 10.10, 11.11, 12.12) and paydays (25th).
  It deliberately includes a real deal, a fake discount, an out-of-stock Shein size, a parser-broken,
  a stale and a removed listing, a snoozed and a muted item, and two compare groups (one Shein clothing).
- It validates input the way the backend must (unsupported URL, missing Shein size, duplicate
  url+variant, bad target price, bad rules/schedule/group) using the same domain functions.
- `previewUrl` does no network access: it derives title/price from the URL. "Check now" updates
  `lastCheckedAt`; active listings succeed and change price 30% of the time; broken/removed ones keep failing.
- `startLogin` puts a session in `LOGIN_IN_PROGRESS`; it becomes `LOGGED_IN` on the next list/verify
  after 5 s. The real flow will be driven by the backend's browser.

## Backend side

- Errors: every error response is a Spring `ProblemDetail` (`application/problem+json`) whose `detail` is the
  user-facing message, built in `ApiExceptionHandler` (`backend/.../web/`). Throw `NotFoundException` (404),
  `ConflictException` (409) or `BadRequestException` (400) with a plain-English message; the frontend shows it
  verbatim. Bean-validation failures on bodies (`@Valid`) and parameters (constraint annotations on path/query
  params) become 400 with the constraint `message`s joined, so always give constraints an explicit,
  user-readable `message`. Malformed JSON and unconvertible path/query values are 400 with generic text;
  anything unexpected is logged and returned as 500 "Something went wrong on the server."
- CORS: `/api/**` allows the origins in `price-watcher.cors.allowed-origins` (default the Vite dev server,
  `http://localhost:5173`) for GET/POST/PUT/PATCH/DELETE. Only matters when `VITE_API_BASE_URL` points
  cross-origin; the dev proxy needs none.
- JSON wire format (Jackson 3, `config/JacksonConfig`): Jackson 3's defaults already write `Instant` as ISO-8601
  strings (UTC, `...Z`), enums by name and nulls explicitly (nullable fields are never omitted; keep it that
  way — do not set `default-property-inclusion`). `JacksonConfig` adds one rule: every `BigDecimal` is written
  as a plain number without trailing zeros (`1290`, `89.5`), so a price is identical whether it came from the
  DB (`NUMERIC(12,2)`, scale 2) or was just computed. Ids are DB `BIGINT`s exposed as strings: DTO records
  carry `String id`, and path ids are taken as strings — a non-numeric id is a 404 "Item X not found.", not a 400.
- Items (`web/ItemController`, `web/HealthController` → `item/ItemService`): `PATCH /api/items/{id}` binds to
  `ItemUpdate`, a setter class that records whether `targetPrice` was present, because Jackson calls the setter
  for explicit `null` too (absent = unchanged, `null` = clear); `notes: null` is treated as unchanged. The
  "check" endpoints return 200 with the health even when the page could not be read; `preview`/add answer 502
  only when the page cannot be loaded at all. The scrape-triggering endpoints and status transitions are
  described in CHECK_PIPELINE.md.
- Alert rules, snooze, mute (`web/AlertRuleController`, `ItemController` → `alert/AlertRuleService`,
  `ItemService`): the PUT alert-rules body and the snooze body are bound as raw `JsonNode`, not typed DTOs, so a
  wrong shape (object instead of array, `"enabled":"true"`, `"days":"3"`, `2.5`) gets the frontend's exact
  validation message instead of the generic "not valid JSON" 400. The item is looked up first, so an unknown id is
  404 even with a bad body (as in the mock). `AlertRule.percent` is omitted from JSON for non-`PERCENT_DROP`
  kinds, and a `percent` sent on another kind is dropped on save (the DB CHECK requires it null). PUT deletes the
  item's rows and re-inserts them with positions 0..n-1. The alert engine reads rules through
  `AlertRuleService.enabledRules(itemId)` and silencing through `WatchedItem.silencedAt(now)`.
- Compare groups (`web/CompareGroupController` → `compare/CompareGroupService`): validation runs in the mock's
  order — (PUT: unknown group 404 first) blank/missing name 400, ids de-duplicated, each id looked up (unknown or
  non-numeric → 404 "Item X not found."), then the <2-items and Shein-clothing rules (400). `cheapest` is never
  stored: every response recomputes it from the members' current price/stock/status (`Cheapest.of`, ties compared
  with `BigDecimal.compareTo`, listed in group order). PUT replaces the member rows. Deleting an item drops it from
  groups via the DB cascade without re-validating the group.
- Sessions (`web/SessionController` → `session/SessionService`): `{platform}` is taken as a string and must be
  exactly `LAZADA`/`SHOPEE`/`SHEIN`; anything else (also lower case) is 404 "Unknown platform X." like the mock,
  instead of Spring's enum-conversion 400. Login/verify flow: CHECK_PIPELINE.md.
- Schedule (`web/ScheduleController` → `schedule/ScheduleService`): the PUT body is a raw `JsonNode` (same reason
  as alert rules), checked in `scheduleProblem`'s order; a wrong type fails the check it belongs to (e.g.
  `"intervalHours":"5"` → the interval message, `2.5` or `"300"` jitter → whole seconds). `saleModeUntil` must be an
  ISO instant (`Z` or offset); JS-only formats such as a bare date are rejected. `intervalHours` comes back as a
  JSON double (`5.0`).
