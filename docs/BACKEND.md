# Backend (Spring Boot)

Spring Boot 4.2 on Java 25, Maven wrapper, package `com.pm.price_watcher`. Conventions for new code are in
`backend/CLAUDE.md` (interface first for services, `@ConfigurationProperties`, native queries, validation,
secrets only in the local profile).

## Layout

```
com.pm.price_watcher
├─ domain/       enums shared by API, DB and logic (Platform, ItemCategory, ListingStatus, AlertRuleKind, SessionStatus,
│                HealthStatus) + pure rule helpers (ProductUrls: platform detection/canonical url; Money.formatThb)
├─ item/         ItemService (the watchlist, shared by REST and the Telegram bot), ItemCheckService (check pipeline),
│                HealthClassifier, ItemCheckedEvent, and the API records (WatchedItem, PricePoint, ItemHealth, ...)
├─ deal/       DealService + DealAssessor (deal verdict, port of pricing.ts) and the DealAssessment record
├─ alert/      AlertRuleService (per-item rule config: GET/PUT validation, enabledRules for the alert engine), AlertRule;
│              alert engine (AlertService, AlertEvaluator, AlertMessages), Notifier + LoggingNotifier, DailySummary (ALERTS.md)
├─ compare/    CompareGroupService (CRUD + validation), CompareGroupView with Cheapest.of (port of cheapestInGroup)
├─ session/    SessionService (platform_session state) + PlatformSessionManager / MockPlatformSessionManager (see CHECK_PIPELINE.md)
├─ schedule/   ScheduleService: schedule settings (GET/PUT validation) and effective(); CheckScheduler + SchedulingConfig (background jobs)
├─ telegram/  Telegram bot: TelegramClient (HTTP transport), BotCommandHandler (commands), TelegramPoller (long poll),
│              TelegramNotifier, TelegramBotCondition (on only with a real token; see TELEGRAM.md)
├─ scrape/       ProductScraper + MockProductScraper, ShortLinkResolver + HttpShortLinkResolver (see CHECK_PIPELINE.md)
├─ persistence/  JPA entities (*Entity) + Spring Data repositories, one per table (see DATABASE.md)
├─ config/       PriceWatcherProperties (price-watcher.*), CorsConfig, JacksonConfig (wire format, see API.md)
└─ web/          controllers; ApiException + NotFound/Conflict/BadRequest, ApiExceptionHandler (see API.md, Backend side)
```

Services take and return the API records (ids as strings) rather than entities, so the Telegram bot can call
`ItemService` directly. Pure domain rules (platform detection, health) are static helpers ported 1:1 from
`frontend/src/domain/`, not Spring beans.

Entities carry the `Entity` suffix so API DTOs can use the contract names (`WatchedItem`, `AlertRule`, ...).

## Running locally

1. Postgres on `localhost:5432`, database `price_watcher` (postgres/postgres). Windows dev box: docker container
   `my-postgres`. Linux cloud container: apt Postgres 16 cluster, no docker — start it with
   `pg_ctlcluster 16 main start` after every container restart (check with `pg_lsclusters`). Apply the schema
   once (and after every schema change) — see DATABASE.md.
2. Local profile: `backend/config/application-local.yaml` (gitignored) holds the DB credentials and any secret
   (Telegram token). Create it from `backend/config/application-local.example.yaml`. Spring Boot picks up
   `./config/application-{profile}.yaml` from the **working directory**, so start the app from `backend/`;
   the file is never on the classpath or in the jar.
3. Build/run with JDK 25 (`JAVA_HOME` must point at it; an older `java` on PATH fails with "release version 25
   not supported"):

```bash
cd backend
export JAVA_HOME=~/.jdks/openjdk-25.0.1             # any JDK 25 (Windows dev box)
./mvnw clean verify                                    # needs the local DB up
./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # serves http://localhost:8080
```

Linux cloud container: JDK 25 is the apt package `openjdk-25-jdk-headless` (JDK 21 is also installed, so always
set `JAVA_HOME`), and `mvnw` is committed without the executable bit, so call it through `bash`:

```bash
cd backend
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
bash mvnw -B clean verify
bash mvnw spring-boot:run -Dspring-boot.run.profiles=local   # stop: pkill -f PriceWatcherApplication
```

`application.yaml` has no credentials, so starting without the `local` profile fails to connect.

## Configuration (`price-watcher.*`)

Bound to the `PriceWatcherProperties` record and validated at startup; defaults in `application.yaml`.

| Key | Default | Meaning |
|---|---|---|
| `zone` | `Asia/Bangkok` | Time zone of the daily summary (deal daily closes use a fixed UTC+7, like the frontend) |
| `cors.allowed-origins` | `[http://localhost:5173]` | Browser origins allowed to call `/api/**` cross-origin |
| `telegram.enabled` | `true` | `false` keeps the bot off even with a token; tests set it via `src/test/resources/config/application.yaml` |
| `telegram.token` | `""` (local profile) | BotFather token; blank/placeholder = bot off, alerts only logged (TELEGRAM.md) |
| `telegram.allowed-chat-ids` | `[]` | Chats allowed to use the bot; alerts go to all of them |
| `telegram.daily-summary-time` | `09:00` | Local time (in `zone`) of the daily summary |
| `scheduler.enabled` | `true` | `false` registers no background job (scheduled checks, daily summary); tests set it via `src/test/resources/config/application.yaml` |
| `scheduler.tick` | `1m` | How often the scheduler checks whether a run is due (schedule settings are re-read each tick) |
| `mock-scraper.out-of-stock-probability` | `0.03` | Mock scraper: chance a visit finds the item sold out (`MockScraperProperties`) |
| `mock-scraper.no-price-probability` | `0.02` | Mock scraper: chance a visit finds no price (2 in a row → PARSER_BROKEN) |
| `mock-scraper.max-step-percent` | `3` | Mock scraper: largest price move per visit |
| `mock-session.login-delay` | `5s` | Mock session manager: how long a login stays `LOGIN_IN_PROGRESS` (`MockSessionProperties`) |

## Tests

- No Testcontainers: tests that need the database use `@SpringBootTest @ActiveProfiles("local")` against the
  same local `price_watcher` db, so the local profile file and schema must exist. Tests that write must be
  `@Transactional` so they roll back (identity sequences still advance).
- Web-layer tests use `@WebMvcTest` (`org.springframework.boot.webmvc.test.autoconfigure`) with `MockMvcTester`
  and need no database; import `CorsConfig` and enable `PriceWatcherProperties` when CORS matters
  (see `ApiExceptionHandlerTests`).
- Endpoint tests that need the DB (e.g. `item/ItemApiTests`) use `@SpringBootTest @AutoConfigureMockMvc
  @Transactional` with `@MockitoBean` for `ProductScraper` and `ShortLinkResolver` (no network in tests).
  MockMvc runs in the test's transaction, so all requests share one persistence context: call
  `EntityManager.flush()` before asserting with `JdbcTemplate`, and `clear()` after changing rows with SQL,
  or you read stale data. `@RecordApplicationEvents` captures `ItemCheckedEvent`s.
- Exception: `session/SessionApiTests` cannot roll back, because mock logins finish on another thread and
  commit. It snapshots the `platform_session` rows before each test and writes them back after (with a 1 s login
  delay); follow that pattern for anything asynchronous. `alert/AlertServiceTests` is likewise not transactional (alerts are
  sent after commit) and deletes its items afterwards.
- Windows only: start the app from PowerShell, not the agent's Git Bash sandbox (Tomcat fails there with "Unable to establish
  loopback connection"). The same applies to anything opening a `java.net.http.HttpClient`, which is why
  `HttpShortLinkResolver` creates its client per call instead of at startup.
