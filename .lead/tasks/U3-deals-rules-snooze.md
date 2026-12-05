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

**Status: DONE** (2026-12-05). Not committed. `cd backend && JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 bash mvnw -B clean verify`
→ BUILD SUCCESS, **90 tests** (was 64), 0 failures/errors/skips. Dev DB `watched_item`/`alert_rule` = 0 rows after the run.
No schema change (existing `alert_rule`, `watched_item.snoozed_until/muted` sufficed).

### Files (backend/src/main/java/com/pm/price_watcher/)
- New `domain/DealVerdict` enum.
- New `deal/DealAssessment` (record, contract shape; BigDecimal percents/median so JacksonConfig strips trailing zeros: `-15`, `13.6`),
  `deal/DealAssessor` (pure static port of `pricing.ts assessDeal`: window `now-30d < t <= now`, in-stock only, Bangkok-day
  closes via fixed UTC+7 `floorDiv(t+7h, day)` with later point winning, median (even = mean), round1 via `Math.round` in
  doubles = JS semantics, verdict order/strings identical, `lowest()` = ATL/low30d tie → most recent),
  `deal/DealService` + `DealServiceImpl` (`assess(id)` uses `ItemService.get/history`; `assessAll()` one query
  `PriceObservationRepository.findAllPriced()` grouped by item).
- New `alert/AlertRule` (record `kind, enabled, percent` with `@JsonInclude(NON_NULL)` on percent → key absent for other kinds),
  `alert/AlertRuleService` + `AlertRuleServiceImpl`: `rules(id)`, `replace(id, JsonNode)` (404 first, then validation with the
  mock's messages: "Alert rules must be a list.", "Unknown alert rule kind: X." (missing kind/null element → "undefined"),
  "Alert rule K needs enabled true/false.", "Percent drop must be between 1% and 90%."; percent dropped on non-PERCENT_DROP;
  delete + re-insert positions 0..n-1), `enabledRules(long itemId)` for U5.
- `persistence/AlertRuleRepository`: native `findByItem(itemId)` (ordered by position), `@Modifying deleteByItem(itemId)`.
- `persistence/PriceObservationRepository`: + `findAllPriced()`.
- `item/ItemService(+Impl)`: `MAX_SNOOZE_DAYS=365`, `snooze(id, Double days)` (404 first; null/fractional/<1/>365 → 400
  "Snooze for 1 to 365 whole days."; `snoozedUntil = now(ms) + days*24h`), `mute(id)`, `unmute(id)` (clears muted + snoozedUntil).
- `item/WatchedItem`: + `silencedAt(Instant now)` = `muted || snoozedUntil > now` (not serialized; has a parameter).
- `item/PricePoint.from` made public (used by deal service).
- `web/DealController` (#9 `GET /api/items/{id}/deal`, #23 `GET /api/deals`), `web/AlertRuleController` (#11 GET, #12 PUT bare
  array as `JsonNode`), `web/ItemController` (+#13 snooze body read as `JsonNode` so `"3"`/`2.5`/`{}` give the contract message,
  #14 mute, #15 unmute).
- `config/PriceWatcherProperties` Javadoc: `zone` no longer claimed to drive deal day buckets.

### Tests (new)
- `deal/DealAssessorTests` (15): pricing.test.ts port + empty history, no price, 6 vs 7 days, rounded-threshold boundaries
  (-10 / -9.96 / -9.9, +10 / +10.04 / +10.1), fake-discount boundaries (exactly 30% claim, exactly -5%, 29.9%), fake beats pricier,
  real beats fake, 30-day exclusive lower bound + future excluded, OOS ignored, tie → most recent, even median,
  Bangkok midnight (16:59Z vs 17:00Z), hourly sale checks, fractional ฿ formatting.
- `deal/DealApiTests` (3): stored history incl. no-price row excluded and ATL outside window, JSON numbers; `/api/deals` one per
  item and identical to per-item; 404.
- `alert/AlertRuleApiTests` (7): default rules + percent key only on PERCENT_DROP; PUT replace/order/duplicates/percent dropped,
  enabledRules; inclusive 1/90; every validation message and nothing saved on error; 404s (numeric + "abc") for all 5 endpoints;
  snooze time/limits/bad bodies; mute+snooze independence, unmute clears both.
- `alert/SilenceTests` (1): silencedAt incl. snooze ending exactly now = expired.

### Docs (/document-changes ran)
- `docs/DOMAIN_RULES.md` "Backend ports": DealAssessor (doubles + JS rounding on purpose, fixed UTC+7, priced observations only,
  single-query /deals), alert-rule/snooze validation ports, `silencedAt` semantics.
- `docs/API.md` "Backend side": alert-rules/snooze bodies as raw JsonNode and why, 404-before-400, percent omission/dropping,
  PUT delete+reinsert, U5 read API.
- `docs/BACKEND.md`: layout gains `deal/` and `alert/`; `zone` config row corrected (deal buckets don't use it).
- Not documented: test structure, individual records (self-evident).

### Facts for U4–U6
- U5: rules via `AlertRuleService.enabledRules(long itemId)` (list of `AlertRule(kind, enabled, percent)`, saved order, percent
  only on PERCENT_DROP, duplicates possible — evaluate each). Silence via `event.item().silencedAt(now)` (ItemCheckedEvent's
  WatchedItem). Snooze/mute only stored; no alert behaviour implemented here.
- U5/U6: `DealAssessor.lowest(List<PricePoint>)` and `DealService.assess(id)` are reusable (e.g. /show could print the verdict
  explanation). `ItemService.snooze/mute/unmute` take string ids for a future bot command.
- PUT alert-rules returns the normalized saved list (percent as JSON `10.0`-style double; JS reads it as 10).
- Missing/empty request body on snooze/PUT gives the generic 400 "The request body is missing or is not valid JSON." (before the 404
  check) — the frontend always sends a body.
