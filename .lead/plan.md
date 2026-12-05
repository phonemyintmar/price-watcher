# Price Watcher — Lead plan (backend run)

**RESUMED 2026-12-05 (cloud Linux container; scheduled run, no user Qs). Env differs from RESUME.md: Linux, JDK 21 on PATH, Postgres not running — env setup task E0 first. Final: branch claude/awesome-meitner-slakvx, open PR (no merge), no Claude co-author lines.**

Previous (frontend) run archived in `.lead/archive-frontend-run/`.

## Goal
Build the Spring Boot backend in `backend/` (Maven) that serves every API the existing React frontend (`frontend/`) uses, persisted in Postgres (`localhost:5432`, db `price_watcher`, postgres/postgres, plain DDL — no Flyway/Liquibase). Add a Telegram bot (long polling, mocked token for now) with a separate command-handler interface/class, and the alert rules engine. Scraping/Playwright/login is mocked: scrape calls return mock data; docs must list what must be replaced later.

## Acceptance criteria (draft — refine after research)
AC1  `mvn` build of backend is clean (compile + tests) before and after changes; app starts against local Postgres.
AC2  DDL script creates the schema; applied to `price_watcher` db; no migration tool.
AC3  Every endpoint the frontend API layer calls (per docs/API.md + frontend client) is implemented with matching paths, DTO shapes, enums and error conventions.
AC4  Scraper behind an interface with a mock implementation (mock price/stock/title data); short-link resolution (shp.ee, s.lazada.co.th) behind an interface. Docs list what to replace for real Playwright/login.
AC5  Telegram bot: long polling, token from config (mock/placeholder, bot disabled or mocked if no real token); command handling via a separate interface + implementation class(es).
AC6  Commands: /add <url> [target] (resolves short links, saves item), /show <id>, /list (current, lowest seen, target), /remove <id>, /history <id> (text; chart optional).
AC7  Alerts: price <= target; new all-time low; back in stock (after out-of-stock); scraper broken = no price twice in a row → message owner. Delivered via Telegram (notifier interface).
AC8  Tests cover alert rules, command handling, and API controllers; all pass.
AC9  docs/ updated via /document-changes per unit, incl. "what needs replacing" for mocked scraping.

## Scope
In: backend APIs, DB DDL, Telegram bot (mock token), alert rules, mock scraper. Out: Playwright, real login, real parsers.

## Docs state
docs/ has API.md, DOMAIN_RULES.md, FRONTEND_UI.md, OVERVIEW.md (frontend-focused). backend/CLAUDE.md exists.

## Env facts (research/backend-setup.md)
- Boot 4.2.0, Java 25, pkg com.pm.price_watcher; build needs JAVA_HOME=C:/Users/Phone Myint/.jdks/openjdk-25.0.1 (PATH java is 17). Baseline build PASS with JDK 25.
- Deps now: webmvc, lombok, webmvc-test only. No JPA/JDBC/pg driver/validation.
- Postgres in docker `my-postgres` (PG 18.4); db price_watcher exists; psql via `docker exec -e PGPASSWORD=postgres my-postgres psql -U postgres -d price_watcher`.
- backend/CLAUDE.md: ./mvnw only; interface-first; @ConfigurationProperties; native queries over JPQL; validate inputs; secrets in local profile; YAGNI.

## Domain facts (research/domain-rules.md)
- Server owns: deal verdict (30d median, Bangkok-day closes), ATL/30d low, health + needsAttention, compare groups, platform detection, snooze, schedule, sessions, add validation (409 dup url+variant, Shein variant required, target>0).
- Alert kinds: AT_OR_BELOW_TARGET, PERCENT_DROP(1–90), ALL_TIME_LOW, BACK_IN_STOCK, PRICE_INCREASE; PUT replaces list. User (d) scraper-broken = built-in owner notification (health PARSER_BROKEN).
- No user/chat model in frontend → owner chat id from config.
- Gaps: PERCENT_DROP/PRICE_INCREASE semantics, dedup, who sets REMOVED/PARSER_BROKEN, sale-mode expiry, shp.ee not detected.

## Decisions (user, 2026-12-06)
- PERCENT_DROP / PRICE_INCREASE: implement vs previous check's price.
- Dedup: fire on transition (target: on crossing into <=target, re-arm when above; ATL: strictly new low; back-in-stock: once per out->in; scraper-broken: once per streak of >=2 no-price). PLUS a daily summary message each day.
- Telegram: allow-list of chat ids in config; one shared watchlist (web + bot); alerts to all allowed chats; others ignored.
- Scheduler: yes — scheduled checks via mock scraper using schedule settings (interval, jitter, sale-mode hourly).

## Lead decisions
- Telegram via plain HTTP Bot API (getUpdates long poll) behind interfaces; blank/placeholder token => polling disabled, notifier logs instead.
- /history: text (recent prices + simple sparkline), no image chart.
- Short-link resolution = real HTTP redirect follow (not scraping) behind interface; mock-free.
- Daily summary at configurable local time (default 09:00 Asia/Bangkok).
- Shein via /add needs a variant arg; otherwise usage error.
- Build: JAVA_HOME must be JDK 25; tests may require local Postgres up.

## Units / status (sequential — shared pom/schema/docs)
- U1 foundation — DONE (JPA ddl validate; schema backend/src/main/resources/db/schema.sql; local profile backend/config/application-local.yaml; tests use dev db w/ rollback; start app from PowerShell not Git Bash; docs: BACKEND.md, DATABASE.md new; API.md, OVERVIEW.md)
- U2 items core (platform detection, mock scraper, short-link resolver, check pipeline, health classification, item endpoints #1-8,10,16,17,4,22) — DONE (61 tests; hook com.pm.price_watcher.item.ItemCheckedEvent(itemId, previous, current, item) fired in check tx incl. first check on add; numeric ids; 2x no-price → PARSER_BROKEN; JacksonConfig money no trailing zeros; scrape inside tx (shortcut); docs: CHECK_PIPELINE.md new; API, BACKEND, DATABASE, DOMAIN_RULES, OVERVIEW)
- E0 env setup — DONE (JDK25 apt /usr/lib/jvm/java-25-openjdk-amd64; PG16 `pg_ctlcluster 16 main start`; `bash mvnw -B clean verify` 61 tests green; see research/env-linux.md)
- U2b U2 recheck fixes (short-link no-redirect 400, dup race 409, REMOVED→ACTIVE rule) — DONE (64 tests; docs: CHECK_PIPELINE, API, DATABASE, BACKEND)
- U3 deals + alert-rules + snooze/mute (#9,11-15,23) — DONE (90 tests; U5 hooks AlertRuleService.enabledRules(long), WatchedItem.silencedAt(now); deal days fixed UTC+7; docs: DOMAIN_RULES, API, BACKEND)
- U4 compare groups + sessions(mock) + schedule settings (#18-21,24-28) — DONE (105 tests; U5 reads ScheduleService.effective(); mock PlatformSessionManager; docs: CHECK_PIPELINE, API, DOMAIN_RULES, BACKEND, OVERVIEW)
- U5 alert engine + scheduler + daily summary + Notifier interface — DONE (136 tests; alert.Notifier#send(String), logging impl; scheduler toggle price-watcher.scheduler.enabled; scraper-broken bypasses silence; docs: ALERTS.md new, OVERVIEW, BACKEND, DATABASE, CHECK_PIPELINE, DOMAIN_RULES)
- U6 Telegram bot (long poll, command handler interface, commands, allow-list, Telegram notifier) — DONE (164 tests; telegram.enabled + real-looking token gate; docs: TELEGRAM.md new, OVERVIEW, BACKEND, ALERTS)
- V final verification — DONE (lead build 164/164 green; independent review PASS all criteria, no must-fix; .lead/research/final-review.md). PR blocked: GitHub 403 on push.
