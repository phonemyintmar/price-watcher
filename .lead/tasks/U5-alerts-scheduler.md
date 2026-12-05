# U5 — Alert engine, scheduler, daily summary

## Goal
Make alerts actually fire. After every check (manual or scheduled), evaluate the item's rules with transition-based dedup and send messages through a `Notifier` interface. Run checks on a schedule driven by the stored schedule settings. Send a daily summary. U6 will plug a Telegram notifier in; here the default notifier just logs.

## Read first
- .lead/plan.md (user decisions: dedup, daily summary, scheduler)
- .lead/tasks/U1..U4 Worker reports (check-pipeline hook from U2, rule/silence read API from U3, schedule read API from U4, alert-state columns from U1)
- .lead/research/domain-rules.md (alert model, health/parser-broken)
- backend/CLAUDE.md; docs/ files listed in plan.md

## Alert rules (user-confirmed semantics)
- AT_OR_BELOW_TARGET: needs item target price; fires when price goes from > target (or unknown/never alerted) to <= target; re-arms once price goes back above target.
- ALL_TIME_LOW: fires only when the new price is strictly lower than every previously seen price (first-ever observation does not fire).
- BACK_IN_STOCK: fires once per out-of-stock → in-stock transition (requires a previous out-of-stock observation).
- PERCENT_DROP (percent X, may have several): fires when new price <= previous observed price × (1 − X/100).
- PRICE_INCREASE: fires when new price > previous observed price.
- Scraper broken (built-in, not a rule, always on): when an item returns no price twice in a row, notify; once per streak; re-arms after a successful price. Not silenced by mute/snooze (it's an operator alert) — document this choice.
- Disabled rules don't fire. Muted / currently-snoozed items don't send price alerts, but alert state must still advance (so unmuting doesn't replay stale alerts).
- Messages: concise, include item id, title, platform, old→new price in THB, target, and the URL.

## Requirements
1. `Notifier` interface (send text to all recipients) + logging implementation as default bean (U6 replaces it with Telegram when a real token is configured).
2. Alert evaluator as a pure, well-tested component (input: item, rules, previous state/observation, new observation → list of alerts + new state), plus a service wired to U2's check hook that persists state and calls the notifier. Notifier failures must not break the check pipeline.
3. Scheduler: periodically checks all items based on schedule settings (interval hours, jitter, sale-mode hourly); re-reads settings each cycle so PUT /api/settings/schedule takes effect without restart. Must be disable-able via config (and disabled in tests). Avoid overlapping runs.
4. Daily summary at configurable local time (default 09:00 Asia/Bangkok, via config): per item current price, lowest seen, target, and a flag for items needing attention (parser broken / removed / stale); sent through the Notifier. Keep the summary formatter reusable (U6's /list uses similar data).
5. Tests: exhaustive evaluator unit tests for each rule and the dedup/re-arm transitions, mute/snooze, scraper-broken streak; scheduler interval calculation; summary formatting. `./mvnw clean verify` green on JDK 25.
6. Smoke: start the app with a short interval / forced mock outcomes (via config) and confirm alerts are logged; stop it; clean up test rows.

## Finish with
After implementing and verifying, run the /document-changes skill (docs: alert semantics, dedup, scheduler, daily summary, config keys). Then append your detailed report to this file.

---
## Worker report
