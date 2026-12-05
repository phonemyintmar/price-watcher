# U1 — Backend foundation

## Goal
Give the Spring Boot app in `backend/` everything later units need: Postgres persistence, the full DB schema (plain DDL, applied to the live db), config properties skeleton, API error conventions and CORS. No business endpoints yet.

## Read first
- .lead/plan.md (decisions sections)
- .lead/research/backend-setup.md (versions, JDK 25 JAVA_HOME, docker psql command, CLAUDE.md conventions)
- .lead/research/api-contract.md (sections 1, 3, 4, 8, 10 — DTOs, enums, wire conventions, error body)
- .lead/research/domain-rules.md (what state the domain needs)
- backend/CLAUDE.md, docs/OVERVIEW.md, docs/API.md

## Requirements
1. Add the dependencies needed for Postgres persistence and input validation (Boot 4.2 starter names). Choose JPA or JDBC; follow CLAUDE.md (native queries preferred over JPQL). No Flyway/Liquibase; Hibernate must NOT generate/alter schema.
2. `application.yaml`: datasource for localhost:5432/price_watcher. Credentials (postgres/postgres) and any secret (later the Telegram token) go in a local profile file that is clearly local-only (e.g. application-local.yaml) per CLAUDE.md; make running locally straightforward and document how.
3. DDL: a single checked-in SQL file (e.g. backend/src/main/resources/db/schema.sql or backend/db/schema.sql — your call, document it) that creates ALL tables needed by the whole run, so later units don't need schema changes:
   - watched items (all WatchedItem fields from the contract: url, platform, variant, title, image, current price, stock, listing status, target price, notes, snoozedUntil, muted, removalDismissed, timestamps, last check/last success, etc.)
   - price observations / history (price nullable for "no price", in-stock flag, observed at)
   - alert rules per item (kind + params e.g. percent + enabled)
   - alert state per item for transition dedup: target-condition active flag, last alerted all-time low, last known stock state, consecutive no-price count, scraper-broken alerted flag, last observed price (adapt as you see fit)
   - compare groups + membership
   - platform sessions (one row per platform)
   - schedule settings singleton (defaults per contract)
   - telegram state (last update offset) — chat allow-list lives in config, not DB
   - use sensible constraints (FKs with ON DELETE CASCADE where the contract says delete cascades, unique url+variant, check constraints for enums).
   Make the script idempotent (IF NOT EXISTS) and apply it to the live `price_watcher` db via the docker psql command from research. FIRST check whether the db already has tables; if it has unrelated/conflicting tables, stop and report instead of dropping anything.
4. Persistence layer skeleton: entities/records + repositories (interfaces first) for the tables above — enough for later units; no business logic.
5. Typed config via @ConfigurationProperties for upcoming settings (e.g. `price-watcher.telegram.token`, `.allowed-chat-ids`, `.daily-summary-time`, `.zone` default Asia/Bangkok, mock scraper knobs). Placeholders only; leave wiring to later units if simpler. Keep YAGNI.
6. Global error handling matching the contract: non-2xx with a JSON body carrying `detail`/`message` shown verbatim to the user; 400 validation, 404 unknown id, 409 conflict. Provide reusable exceptions (NotFound/Conflict/BadRequest-style) for later units.
7. CORS allowing the Vite dev origin (localhost:5173) for /api/** (harmless if proxy used).
8. Tests: decide how tests reach a DB (local Postgres is acceptable; Testcontainers optional). `./mvnw clean verify` must pass with JAVA_HOME = JDK 25 and the local DB running. Keep the existing contextLoads test green.
9. Verify the app actually starts (run it briefly with the local profile, confirm it connects, then stop it).

## Must not change
frontend/; docs/ only via /document-changes.

## Done when
- Build+tests pass (JDK 25), app starts and connects, schema applied (list tables via psql), error handler + CORS in place.

## Finish with
After implementing and verifying, run the /document-changes skill. Then append your detailed report (files changed, what changed and why, test results, schema table list, how to run locally, which docs/ files were created or updated) to this file.

---
## Worker report

**Status: DONE** (2026-12-06). `./mvnw clean verify` on JDK 25 = BUILD SUCCESS, 10 tests, 0 failures.

### Decisions
- Persistence: **Spring Data JPA** (Hibernate 7.4), `ddl-auto: validate` (never creates/alters; fails fast if entities drift from the DB), `open-in-view: false`, `spring.sql.init.mode: never`. Repositories are bare `JpaRepository` interfaces; later units add native queries as needed (CLAUDE.md).
- Schema file: `backend/src/main/resources/db/schema.sql` (idempotent: IF NOT EXISTS + ON CONFLICT DO NOTHING seeds; never drops).
- Local profile: `backend/config/application-local.yaml` (gitignored, outside the classpath so never packaged; Boot loads `./config/application-{profile}.yaml` from the working dir = `backend/`). Template committed: `backend/config/application-local.example.yaml`.
- Tests reach the DB via `@ActiveProfiles("local")` against the same local `price_watcher` db (no Testcontainers). Writing tests use `@Transactional` rollback. Web tests use `@WebMvcTest` + `MockMvcTester`, no DB.
- IDs: BIGINT identity (Long); later units must serialise as JSON strings. Entities have an `Entity` suffix so DTOs can use the contract names.
- `percent` and `interval_hours` are DOUBLE PRECISION (contract allows fractions; exact round-trip).

### Files changed / added (backend/)
- `pom.xml`: + spring-boot-starter-data-jpa, spring-boot-starter-validation, org.postgresql:postgresql (runtime).
- `.gitignore`: + `config/application-local.yaml`.
- `src/main/resources/application.yaml`: datasource URL (no creds), JPA validate, sql init never, `price-watcher.*` defaults (zone Asia/Bangkok, cors.allowed-origins [http://localhost:5173], telegram token ""/allowed-chat-ids []/daily-summary-time 09:00).
- `config/application-local.example.yaml` (committed template), `config/application-local.yaml` (local, gitignored; postgres/postgres, blank token).
- `src/main/resources/db/schema.sql`: full schema (below).
- `PriceWatcherApplication.java`: + `@ConfigurationPropertiesScan`.
- `domain/`: Platform, ItemCategory, ListingStatus, AlertRuleKind, SessionStatus enums.
- `persistence/`: WatchedItemEntity, PriceObservationEntity, AlertRuleEntity, ItemAlertStateEntity, CompareGroupEntity, CompareGroupItemEntity (embedded record key `Key(groupId,itemId)`), PlatformSessionEntity (PK = Platform), ScheduleSettingsEntity / TelegramStateEntity (singleton id 1, `SINGLETON_ID`), plus one repository interface per entity.
- `config/PriceWatcherProperties.java` (validated record: zone, cors.allowedOrigins, telegram{token, allowedChatIds, dailySummaryTime}), `config/CorsConfig.java` (/api/** GET/POST/PUT/PATCH/DELETE for configured origins).
- `web/ApiException` (status + user message), `NotFoundException` 404, `ConflictException` 409, `BadRequestException` 400; `web/ApiExceptionHandler` (extends ResponseEntityExceptionHandler → ProblemDetail with `detail`): ApiException, ConstraintViolation, @Valid body (joined constraint messages), parameter validation (HandlerMethodValidationException), malformed JSON ("The request body is missing or is not valid JSON."), type mismatch ("Invalid value 'x' for name."), fallback 500 "Something went wrong on the server." (logged).
- Tests: `PriceWatcherApplicationTests` (+ local profile), `persistence/PersistenceMappingTests` (round-trip all entities, NULLS NOT DISTINCT duplicate → DataIntegrityViolation, seeded singletons/sessions), `web/ApiExceptionHandlerTests` (404/409/400 details, validation body + path var, bad JSON, type mismatch, 500 hiding, CORS allow Vite / reject other origin).

### Schema (applied to live price_watcher; DB was empty before; re-applied twice to prove idempotency)
`\dt`: alert_rule, compare_group, compare_group_item, item_alert_state, platform_session, price_observation, schedule_settings, telegram_state, watched_item (9 tables). Seeds: 3 platform_session rows (NOT_LOGGED_IN), schedule_settings (5h, 30–300s, sale off), telegram_state (offset 0).
Key constraints: watched_item `UNIQUE NULLS NOT DISTINCT (url, variant)`, enum CHECKs, target_price > 0; all children `ON DELETE CASCADE` from watched_item (observations, rules, alert state, group membership) and from compare_group; alert_rule CHECK percent 1–90 only for PERCENT_DROP else NULL, UNIQUE (item_id, position); schedule CHECKs mirror API limits (4–6h, jitter min>=0, max<=900, min<=max); singletons CHECK id=1. price_observation.price nullable (no-price checks); index (item_id, observed_at). item_alert_state: target_condition_active, last_alerted_all_time_low, last_in_stock, last_observed_price, consecutive_no_price, scraper_broken_alerted. platform_session has login_started_at for in-progress tracking.

### Verification
- `JAVA_HOME=~/.jdks/openjdk-25.0.1 ./mvnw clean verify` → 10 tests pass, BUILD SUCCESS. DB left empty after tests (rollback).
- App run: `java -jar target/price-watcher-0.0.1-SNAPSHOT.jar --spring.profiles.active=local` from `backend/` (PowerShell) → profile "local" active, Hikari connected, Hibernate validate OK, Tomcat on 8080; `GET /api/nothing` → 404 problem+json; CORS preflight from http://localhost:5173 → 200 with Access-Control-Allow-Origin. Stopped afterwards.
- Gotcha: launching the app from the agent's Git Bash sandbox failed in Tomcat with "Unable to establish loopback connection" (JDK NIO Unix-domain-socket pipe); same jar from PowerShell starts fine. Environment-only; tests (MockMvc) unaffected.

### How to run locally
```
cd backend
cp config/application-local.example.yaml config/application-local.yaml   # first time only
docker exec -i -e PGPASSWORD=postgres my-postgres psql -U postgres -d price_watcher -v ON_ERROR_STOP=1 < src/main/resources/db/schema.sql
export JAVA_HOME="C:/Users/Phone Myint/.jdks/openjdk-25.0.1"
./mvnw clean verify
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

### Docs (/document-changes ran)
- Created `docs/BACKEND.md` (layout, running locally, local profile location, price-watcher.* table, test DB approach) and `docs/DATABASE.md` (schema lifecycle incl. "IF NOT EXISTS won't add columns → write ALTER", validate gotcha, conventions, per-table purpose/invariants).
- Updated `docs/API.md` (appended "Backend side": ProblemDetail/exception conventions, CORS) and `docs/OVERVIEW.md` (stale "not built yet" backend line; docs map + 2 new entries, API.md description).
- Not documented: individual entity fields/enums (self-evident from code/schema.sql).

### Notes for later units
- Jackson (Boot 4 = Jackson 3) Instant/BigDecimal/ID-as-string serialization not configured yet — U2 should verify wire format (ISO strings, numbers, string ids).
- Give every validation constraint an explicit user-readable `message`; the handler shows it verbatim.
- Deleting an item: rely on DB cascade (`deleteById` on the item), no JPA relationships exist.
- Schema changes: edit schema.sql AND apply an ALTER to the live db (IF NOT EXISTS won't change existing tables).
