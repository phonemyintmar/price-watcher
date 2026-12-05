# RESUME — backend run (paused 2026-12-06 for token limits)

Read this first, then `.lead/plan.md` (goal, AC1–AC9, user + lead decisions, unit statuses). Do NOT read research/task files yourself as lead — point agents at them.

## Where we are
- Phase 1 (plan) — done. Phase 2 (research) — done: `.lead/research/api-contract.md`, `backend-setup.md`, `domain-rules.md`.
- User questions answered (recorded in plan.md "Decisions (user)"): %drop/price-increase vs previous price; fire-on-transition dedup + DAILY SUMMARY; Telegram chat-id allow-list, shared watchlist; scheduled checks with mock scraper.
- U1 foundation — DONE & accepted (see plan.md line for details).
- U2 items core — DONE & accepted.
- U3, U4, U5, U6 — NOT STARTED. Briefs are already written in `.lead/tasks/U3-*.md`, `U4-*.md`, `U5-*.md`, `U6-*.md` (each has a "## Worker report" section to append to).

## U2 status
DONE: 61 tests green; curl smoke passed; DB left empty. /document-changes ran (new docs/CHECK_PIPELINE.md with "What must be replaced later"; updated API, BACKEND, DATABASE, DOMAIN_RULES, OVERVIEW).
Facts for later units:
- Check hook for U5: `com.pm.price_watcher.item.ItemCheckedEvent(itemId, previous, current, item)` — Spring event inside the check transaction, also fired on the first check when an item is added (U5: first observation must not fire ATL; note alerts should send after commit / not break the tx).
- Item ids are numeric (good for Telegram /show <id>).
- 2 consecutive no-price checks → item PARSER_BROKEN (U5 scraper-broken alert should align with this).
- Scraping currently runs inside the DB transaction (`shortcut:` comment) — revisit when real Playwright lands.
- Known gap (frontend, out of this run's scope): the frontend's URL check rejects shp.ee links before reaching the backend; backend accepts them. Mention in final report.

## Next steps on resume (in order, sequential — units share pom/schema/docs)
1. Start with U3 (U2 done). Order: U3 → U4 → U5 → U6: spawn an Opus Worker per unit with the brief file; use the same prompt shape as U2 (env facts below, read brief + prior units' Worker reports + research + backend/CLAUDE.md + docs/BACKEND.md, DATABASE.md, API.md, DOMAIN_RULES.md, CHECK_PIPELINE.md; finish with /document-changes; append report; return ≤120 words).
3. After each unit: check tests + /document-changes ran, update plan.md status line with docs touched.
4. Phase 4: lead runs `./mvnw clean verify` (JDK 25) itself, then a fresh Sonnet Researcher reviews the whole backend against AC1–AC9 + user decisions and checks docs/ match code (≤200 words).
5. Phase 5: report to user.

## Env facts every Worker brief needs
- Build: `cd backend && JAVA_HOME="C:/Users/Phone Myint/.jdks/openjdk-25.0.1" ./mvnw clean verify` (PATH java is 17 → fails).
- Postgres in docker `my-postgres`, db price_watcher, postgres/postgres; psql: `docker exec -e PGPASSWORD=postgres my-postgres psql -U postgres -d price_watcher`.
- Schema: `backend/src/main/resources/db/schema.sql` (plain DDL, idempotent; JPA ddl-auto validate). Local profile: `backend/config/application-local.yaml` (gitignored) + committed `.example.yaml`.
- Start the app from PowerShell (Git Bash → Tomcat loopback error). Tests hit dev db; must roll back/clean up.
- Not a git repo — no commits.
