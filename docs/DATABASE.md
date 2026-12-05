# Database

PostgreSQL (15+; the dev container runs 18), database `price_watcher`. Accessed through Spring Data JPA
(Hibernate); entities and repositories are in `backend/src/main/java/com/pm/price_watcher/persistence/`.

## Schema lifecycle

- The whole schema is one plain-DDL file: `backend/src/main/resources/db/schema.sql`. There is no Flyway or
  Liquibase, and the app never runs the file (`spring.sql.init.mode: never`).
- Apply it by hand; it is idempotent (`CREATE ... IF NOT EXISTS`, seed rows `ON CONFLICT DO NOTHING`) and never
  drops anything:

```bash
cd backend
# Windows dev box (docker container my-postgres)
docker exec -i -e PGPASSWORD=postgres my-postgres psql -U postgres -d price_watcher -v ON_ERROR_STOP=1 < src/main/resources/db/schema.sql
# Linux cloud container (apt Postgres 16 cluster, no docker)
PGPASSWORD=postgres psql -h localhost -U postgres -d price_watcher -v ON_ERROR_STOP=1 -f src/main/resources/db/schema.sql
```

- Hibernate runs with `ddl-auto: validate`: it never creates or alters tables, but startup (and every
  `@SpringBootTest`) fails if an entity does not match the live tables. So a schema change means: edit
  `schema.sql`, apply the change to the live db yourself (`IF NOT EXISTS` will **not** add a column to an
  existing table — write an `ALTER TABLE` for existing databases), then update the entity.

## Conventions

- Enum-like columns are `VARCHAR` holding the Java enum names (`@Enumerated(STRING)`), guarded by `CHECK`
  constraints listing the allowed values. Adding an enum constant needs the matching `CHECK` updated.
- Money is `NUMERIC(12,2)` baht (`BigDecimal`); timestamps are `TIMESTAMPTZ` (`Instant`).
- Ids are `BIGINT` identity; the API exposes them as JSON strings.
- Child rows are removed by the database (`ON DELETE CASCADE`), not by JPA: deleting a `watched_item` deletes
  its price observations, alert rules, alert state and compare-group memberships. Groups left with fewer than
  2 items stay (matches the API contract).

## Tables

| Table | Holds | Notes |
|---|---|---|
| `watched_item` | Every WatchedItem field from the API contract | `UNIQUE NULLS NOT DISTINCT (url, variant)` (two null variants collide). The 409 "already watching" comes from the `isWatched` pre-check; this constraint catches concurrent adds, and `ItemServiceImpl.add` maps its violation to the same 409. `target_price > 0`. |
| `price_observation` | One row per check: `observed_at`, `price`, `in_stock` | `price` is null when a check found no price (feeds the scraper-broken streak); the history API returns only rows with a price. Index `(item_id, observed_at)`. |
| `alert_rule` | An item's rules in saved order (`position`) | Several rules of one kind allowed; `percent` is required 1–90 for `PERCENT_DROP` and null for every other kind (CHECK). |
| `item_alert_state` | Alert engine memory per item (not exposed by the API) | Lets alerts fire on transitions only: `target_condition_active` (re-arms above target), `last_alerted_all_time_low` (in practice the lowest in-stock price seen so far, the ATL baseline), `last_in_stock`, `last_observed_price` (previous priced check, for PERCENT_DROP / PRICE_INCREASE), `consecutive_no_price` + `scraper_broken_alerted` (one alert per no-price streak). `consecutive_no_price` is maintained by the check pipeline (it drives PARSER_BROKEN, see CHECK_PIPELINE.md); the other columns are the alert engine's. A row is created on an item's first check. Semantics: ALERTS.md. |
| `compare_group`, `compare_group_item` | Groups and their members in group order (`position`) | PK `(group_id, item_id)`; positions may have gaps after item deletes, so always order by `position`. |
| `platform_session` | Backend browser login per platform | Exactly one row per platform, seeded by `schema.sql`. `login_started_at` marks when a `LOGIN_IN_PROGRESS` began. |
| `schedule_settings` | Check schedule | Singleton row `id = 1`, seeded with the contract defaults (5 h, jitter 30–300 s, sale mode off); CHECKs mirror the API limits. |
| `telegram_state` | Telegram long-poll offset (`last_update_id`) | Singleton row `id = 1`. The chat allow-list is config, not DB. |
