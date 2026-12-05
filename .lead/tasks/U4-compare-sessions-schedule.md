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
