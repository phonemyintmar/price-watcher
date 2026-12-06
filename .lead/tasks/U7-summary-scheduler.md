# U7 — Separate scheduler for the daily summary

## Goal
The daily summary (default 09:00 Asia/Bangkok) currently shares Spring's single `scheduling-1` thread with the periodic item checks (`SchedulingConfig` registers both the fixed-delay check tick and the summary CronTrigger). A long `checkAll()` therefore delays the summary. User decision: give the daily summary its own scheduler so it fires on time regardless of check runs.

## Read first
- .lead/tasks/U5-alerts-scheduler.md (Worker report: SchedulingConfig, CheckSchedulerImpl, DailySummaryService, config keys)
- .lead/research/branch-review.md ("should-fix 2")
- docs/ALERTS.md (scheduler + daily summary sections), docs/BACKEND.md (config table)
- backend/CLAUDE.md conventions (YAGNI, interface-first, @ConfigurationProperties)

## Requirements
1. The daily summary runs on a dedicated scheduler/thread, independent from the check tick, so a long-running check run cannot delay it. Checks keep their own (single, non-overlapping) execution.
2. Keep existing behaviour otherwise: summary time from `price-watcher.telegram.daily-summary-time` in `price-watcher.zone`; both jobs still disabled when `price-watcher.scheduler.enabled=false` (tests); no catch-up of missed summaries; failures in summary sending caught and logged.
3. Clean shutdown of the new scheduler (no lingering non-daemon threads).
4. Out of scope (user said leave for now): async Telegram sending on the check thread, optimistic locking on item_alert_state. Don't change them.
5. Test: prove the summary job is not blocked by a running check (e.g. a test where the check job blocks and the summary still fires, or at minimum that the two are registered on different schedulers/threads) — keep it fast and deterministic. `cd backend && JAVA_HOME="C:/Users/Phone Myint/.jdks/openjdk-25.0.1" ./mvnw -B clean verify` green (Postgres up in docker `my-postgres`; local profile file backend/config/application-local.yaml exists).

## Must not change
frontend/; docs/ only via /document-changes; don't commit (lead commits).

## Finish with
After implementing and verifying, run the /document-changes skill. Then append your detailed report to this file.

---
## Worker report

**Status: DONE** (2026-12-06). Not committed. `cd backend && JAVA_HOME="C:/Users/Phone Myint/.jdks/openjdk-25.0.1" ./mvnw -B clean verify`
→ BUILD SUCCESS, **165 tests**, 0 failures/errors/skips.

### Files
- `backend/src/main/java/com/pm/price_watcher/schedule/SchedulingConfig.java` (changed): the check tick stays on the
  registrar (Boot's single `scheduling-1` thread, fixed delay → never overlaps; `runIfDue()` still `synchronized`).
  The daily summary `CronTrigger` (same cron string, same `price-watcher.zone`) is now scheduled on a private
  single-thread `ThreadPoolTaskScheduler` (thread prefix `daily-summary-`), initialised in `configureTasks`.
  `SchedulingConfig` now also implements `DisposableBean`; `destroy()` shuts that scheduler down with the context
  (requirement 3). The summary scheduler is deliberately a field, not a bean: a `TaskScheduler` bean would make Boot's
  `TaskSchedulingAutoConfiguration` back off and the `@EnableScheduling` processor would use it for the check tick
  too, putting both jobs back on one thread.
- New `backend/src/test/java/com/pm/price_watcher/schedule/SchedulingConfigTests.java` (1 test, ~1.9 s, no Spring
  context/DB): builds `SchedulingConfig` with a `CheckScheduler` that blocks on a latch and a mocked
  `DailySummaryService`, summary time = now + 1–2 s (cron has second precision); a Boot-like single-thread
  `scheduling-` scheduler runs the registrar. Asserts the summary fires while the check is still blocked, the check ran
  on `scheduling-*` and the summary on `daily-summary-*`, and after `destroy()` the summary thread has terminated.
  Against the old config (summary on the registrar) the summary latch would time out.

### Unchanged (as required)
- `price-watcher.scheduler.enabled=false` still skips the whole `SchedulingConfig` (so no summary thread is created in
  tests; `AlertServiceTests` still asserts the bean is absent). No catch-up of missed summaries (CronTrigger).
  `DailySummaryServiceImpl.send()` still catches+logs notifier failures; anything else thrown is logged by
  `ThreadPoolTaskScheduler`'s default error handler and the job keeps its schedule.
- No config keys added. Async Telegram sending and `item_alert_state` locking untouched. No frontend changes.

### Smoke
Jar with local profile, `--price-watcher.telegram.enabled=false --price-watcher.scheduler.tick=5s
--price-watcher.telegram.daily-summary-time=<now+40s> --server.port=18087`: the summary was logged by
`LoggingNotifier` on thread `[daily-summary-1]` exactly at the configured second. Process was killed (Windows, no
graceful stop), so graceful shutdown is covered by the unit test only. No DB rows created.

### Docs (/document-changes ran)
- `docs/ALERTS.md` "Scheduled checks" section updated in place (was stale: "single `scheduling-1` thread"): two jobs on
  separate threads, check tick on `scheduling-1` (non-overlapping), summary on its own `daily-summary-1` scheduler
  owned/shut down by `SchedulingConfig`, why it is not a bean, summary may run concurrently with a check run, test
  pointer. Nothing else needed (no new config keys, so `docs/BACKEND.md` table unchanged; OVERVIEW map unchanged).

### Notes
- While I worked, the working tree gained changes I did not make: `backend/CLAUDE.md` and `frontend/CLAUDE.md` staged
  as deleted (files still on disk) and `/CLAUDE.md` added to `backend/.gitignore` and `frontend/.gitignore`. Left
  untouched — presumably the lead's.
