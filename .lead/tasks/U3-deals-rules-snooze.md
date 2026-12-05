# U3 — Deals, alert-rule CRUD, snooze/mute

## Goal
Implement the deal verdict and the per-item alert-rule configuration + snooze/mute endpoints so the frontend's item detail, deals badges and alert settings work against the real backend. (Alert *firing* is U5; this unit only stores/returns config and computes deal verdicts.)

## Read first
- .lead/plan.md, .lead/tasks/U1-foundation.md and U2-items-core.md (Worker reports: services, persistence, check pipeline)
- .lead/research/api-contract.md — endpoints #9, #11–15, #23; AlertRule polymorphic `kind` DTO; DealAssessment; exact messages/thresholds (section 6)
- .lead/research/domain-rules.md — deal verdict (30-day median over Bangkok-day closes, rounding, strict boundaries, explanation text), alert-rule model and validation (PERCENT_DROP 1–90, repeatable), default rules, snooze 1..365 / MAX_SNOOZE_DAYS, mute/unmute semantics
- backend/CLAUDE.md; docs/ files listed in plan.md for U1/U2

## Requirements
1. Deal assessment service + #9 (per item) and #23 (one per watched item) with identical verdict/explanation logic to the frontend mock (port precisely: Bangkok day bucketing, median, rounding, boundary comparisons, message strings).
2. #11/#12: GET and PUT (replace whole list, bare JSON array, polymorphic `kind` discriminator) with validation per research (unknown kind, percent bounds, duplicates rules as the mock does). 404 unknown item.
3. #13 snooze {days 1..365} with exact 400 message; #14 mute; #15 unmute clears muted and snoozedUntil. Return WatchedItem.
4. Expose a small read API the alert engine (U5) can call: enabled rules for an item, and "is item currently silenced" (muted or snoozed until future).
5. Tests: unit tests for deal verdict edge cases (empty history, boundaries, day bucketing across Bangkok midnight), rule validation; WebMvc/integration tests for the endpoints. `./mvnw clean verify` green on JDK 25.

## Must not change
frontend/; docs/ only via /document-changes; don't re-architect U2's services beyond what's needed.

## Finish with
After implementing and verifying, run the /document-changes skill. Then append your detailed report to this file.

---
## Worker report
