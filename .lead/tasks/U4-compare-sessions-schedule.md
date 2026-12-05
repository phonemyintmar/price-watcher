# U4 — Compare groups, platform sessions (mock), schedule settings

## Goal
Implement the remaining frontend endpoints: compare groups, platform login sessions (mocked — real Playwright login is held), and schedule settings (which U5's scheduler will read).

## Read first
- .lead/plan.md, .lead/tasks/U1..U3 Worker reports (persistence, error handling, services)
- .lead/research/api-contract.md — endpoints #18–21, #24–28; CompareGroupView (incl. server-computed `cheapest`), PlatformSession, ScheduleSettings; exact validation messages; the client polls GET /api/sessions every 2s after login and expects LOGIN_IN_PROGRESS immediately
- .lead/research/domain-rules.md — compare rules (Shein only clothing? item membership rules), sessions state machine, schedule limits (interval 4–6h, jitter, sale mode + expiry)
- backend/CLAUDE.md; docs/ files listed in plan.md

## Requirements
1. Compare groups CRUD (#18–21) with validation messages from the contract, `cheapest` computed server-side as the mock does; deleting an item (U2) already removes membership — verify it still works.
2. Sessions (#24–26): always return all 3 platforms. `PlatformSessionManager`-style interface with a MOCK implementation: login returns LOGIN_IN_PROGRESS immediately and transitions to LOGGED_IN after a short delay (async, so polling sees the change); verify returns current/refreshed state. Persist state in the sessions table. Clearly mark as the replacement point for Playwright persistent-profile login.
3. Schedule settings (#27–28) singleton with defaults and exact 400 messages. Provide a read method U5's scheduler will use (effective interval incl. sale-mode hourly and sale-mode expiry if the model has one).
4. Tests for validation + endpoints. `./mvnw clean verify` green on JDK 25.

## Must not change
frontend/; docs/ only via /document-changes.

## Finish with
After implementing and verifying, run the /document-changes skill (docs must state what the mock session manager must be replaced with). Then append your detailed report to this file.

---
## Worker report

**Status: DONE** (2026-12-05). Not committed. `cd backend && JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 bash mvnw -B clean verify`
→ BUILD SUCCESS, **105 tests** (was 90), 0 failures/errors/skips. No schema change (U1's tables sufficed). Dev DB after run:
watched_item/compare_group/compare_group_item 0 rows, platform_session all NOT_LOGGED_IN, schedule_settings defaults.

### Files (backend/src/main/java/com/pm/price_watcher/)
- New `compare/`: `CompareGroupInput` (body record, nullable name/itemIds), `CompareGroupView` (+ nested `Cheapest` with
  static `of(List<WatchedItem>)` = port of cheapestInGroup: price != null, inStock, ACTIVE; BigDecimal compareTo; ties in
  group order; null if none), `CompareGroupService` (constants with the contract messages) + `CompareGroupServiceImpl`:
  list (3 queries: groups, all memberships, items by id), create, update (404 group first, then validation; delete +
  re-insert members), delete (DB cascade). Validation order = mock: name trimmed/blank/missing → 400 "Give the compare
  group a name."; ids de-duplicated (LinkedHashSet); each id via `ItemService.get` → 404 "Item X not found." (also
  non-numeric); <2 → 400; Shein + any non-CLOTHING → 400. Unknown group → 404 "Compare group X not found.".
- New `session/`: `PlatformSession` record; `SessionService` + `SessionServiceImpl`; `PlatformSessionManager` interface
  (REPLACEMENT POINT: `startLogin(platform, LoginListener{loggedIn(label), failed()})` non-blocking, `isLoggedIn(platform)`);
  `MockPlatformSessionManager` (succeeds after `price-watcher.mock-session.login-delay`, default 5s, via
  `CompletableFuture.delayedExecutor`, label "Mock {platform} account"; isLoggedIn always true); `MockSessionProperties`.
  startLogin is NOT @Transactional: commits LOGIN_IN_PROGRESS + login_started_at, then calls the manager; the listener
  writes LOGGED_IN (lastVerifiedAt=now, label if non-null) / NOT_LOGGED_IN in a TransactionTemplate only if the row is
  still LOGIN_IN_PROGRESS. Starting again restarts (like the mock). verify: LOGGED_IN → isLoggedIn ? lastVerifiedAt=now :
  EXPIRED; other states returned unchanged. On ApplicationReadyEvent all LOGIN_IN_PROGRESS rows → NOT_LOGGED_IN (else
  the UI polls forever after a restart). Platform path var must be exactly LAZADA/SHOPEE/SHEIN, else 404
  "Unknown platform X." (mock behaviour, not Spring's 400). List always 3 rows in enum order.
- New `schedule/`: `ScheduleSettings` record, `EffectiveSchedule(Duration interval, int jitterSecondsMin, int
  jitterSecondsMax, boolean saleMode)`, `ScheduleService` (limits + exact messages) + `ScheduleServiceImpl`: PUT body as
  JsonNode, checks in scheduleProblem order (wrong types fail their own check); saleModeUntil null/missing or ISO instant
  (`Instant.parse`, Z or offset) else "Sale mode end date is not a valid date."; stores as given. `get()` reports expired
  sale mode (saleMode && until <= now) as `saleMode:false, saleModeUntil:null` without writing. `effective()` = 1h while
  sale mode active (incl. until == null), else intervalHours.
- New controllers `web/CompareGroupController` (#18–21), `web/SessionController` (#24–26), `web/ScheduleController` (#27–28).
- Changed `persistence/CompareGroupRepository` (+findAllOrdered), `CompareGroupItemRepository` (+findAllOrdered,
  @Modifying deleteByGroup), `PlatformSessionRepository` (+@Transactional @Modifying endInterruptedLogins).
- `src/main/resources/application.yaml`: + `price-watcher.mock-session.login-delay: 5s`.

### Tests (new, 15)
- `compare/CompareGroupApiTests` (5, @Transactional rollback, items inserted via JDBC): trim/dedupe/ties/string id/number
  price `1290` (from 1290.00 vs 1290); cheapest skips OOS/REMOVED/PARSER_BROKEN/no-price and is recomputed after a price
  row change (→ null); all validation messages + statuses, nothing saved; Shein+clothing OK; update replace + 404-before-400
  + non-numeric 404; delete 204 then 404 and members gone; deleting an item unlinks it and keeps the 1-item group.
- `schedule/ScheduleApiTests` (5, rollback): seeded defaults exact JSON + effective 5h; fractional 4.5 and inclusive bounds;
  sale mode hourly, null-until stays on, offset input stored as UTC instant; expired sale mode reads as off + effective
  normal; every message, order (first problem wins), wrong types, nothing saved.
- `session/SessionApiTests` (5, NOT transactional: snapshots + restores platform_session rows; login-delay=1s; @MockitoSpyBean
  manager): 3 platforms exact JSON; login → LOGIN_IN_PROGRESS immediately, polled to LOGGED_IN with mock label, verify
  bumps lastVerifiedAt; verify on NOT_LOGGED_IN unchanged, invalid → EXPIRED; restart reset + late outcome ignored;
  unknown/lower-case platform 404.
- Smoke-tested the running app (local profile) with curl: login → in progress → LOGGED_IN after 5s, verify, schedule
  GET/PUT 400, compare list/404. Session row reset afterwards.

### Docs (/document-changes ran)
- `docs/CHECK_PIPELINE.md`: new section "Platform login sessions (SessionService + PlatformSessionManager)" (commit-before-
  callback, still-in-progress guard, restart reset, mock behaviour); "What must be replaced later": stale sessions bullet
  replaced by concrete Playwright persistent-profile `PlatformSessionManager` spec + "scraper uses the sessions".
- `docs/API.md` Backend side: compare-group validation order / derived cheapest; sessions 404 for platform; schedule raw
  JsonNode, type handling, ISO-only saleModeUntil, `5.0` double.
- `docs/DOMAIN_RULES.md` Backend ports: compare ports; sale-mode expiry rule (reported, not written) + `effective()` contract.
- `docs/BACKEND.md`: layout (compare/, session/, schedule/), `mock-session.login-delay` config row, async test pattern.
- `docs/OVERVIEW.md`: stale backend status line updated (all REST endpoints served); CHECK_PIPELINE map line widened.
- Not documented: individual records/controllers (self-evident).

### Facts for U5 / U6
- U5 scheduler: `ScheduleService.effective()` → `EffectiveSchedule(interval, jitterSecondsMin, jitterSecondsMax, saleMode)`;
  re-read it every run (settings and sale-mode expiry change at runtime); delay = interval + random jitter in [min,max] s.
  No `@EnableScheduling`/TaskScheduler exists yet (mock session manager uses `CompletableFuture.delayedExecutor`, not Spring).
- Sale-mode expiry is computed on read only; the DB row keeps `sale_mode = true` with a past `sale_mode_until` until the next
  PUT. Don't read `ScheduleSettingsRepository` directly for scheduling (ItemServiceImpl still reads intervalHours directly
  for health, which is correct: health ignores sale mode).
- Sessions are not consulted by the scraper/check pipeline yet (mock scraper ignores them).
- U6: `CompareGroupService` / `SessionService` take string ids/platform names like ItemService if a bot command needs them.

### Deviations / notes
- Expired sale mode is shown as off by GET (types.ts comment says it switches itself off; the frontend mock doesn't do it).
- `saleModeUntil` accepts only ISO instants with Z/offset (JS Date.parse is laxer; the UI always sends toISOString()).
- Second login while in progress restarts it (mock behaviour); the earlier pending outcome may finish it first — harmless.
- Cheapest ties listed in group order (mock uses watchlist order; frontend only uses `includes`).
