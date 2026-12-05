# Domain rules

Pure functions in `frontend/src/domain/`, unit-tested next to each file. The mock API uses them to
compute what the backend will return, so the Spring Boot implementation must reproduce the same rules
(or the frontend and backend verdicts will disagree). Thresholds are named constants in each file.

## Price stats and deal verdict (`pricing.ts`)

- Out-of-stock price points never count towards lows or medians (that price was not buyable).
- All-time low and 30-day low return price + timestamp; on a tie the **most recent** occurrence wins.
- The 30-day median is taken over **one closing price per Bangkok calendar day** (UTC+7), not over raw
  points. Otherwise hourly checks during sale mode would outweigh normal days and drag the median down.
- Verdict, evaluated in this order:
  1. `INSUFFICIENT_DATA` — no current price, or fewer than 7 distinct days of in-stock data in 30 days.
  2. `REAL_DEAL` — at least 10% below the 30-day median (even if a big discount is also advertised).
  3. `FAKE_DISCOUNT` — advertises at least 30% off `originalPrice`, but the price is less than 5% below
     the median (i.e. the "was" price is inflated).
  4. `PRICIER_THAN_USUAL` — more than 10% above the median.
  5. `NORMAL` — otherwise.
- The `FAKE_DISCOUNT` explanation says "N% above the usual 30-day median" only when the rounded
  difference is at least 1% above; otherwise (including slightly below) it says "about the same as",
  never "0% above".

## Health (`health.ts`)

- Worst status wins: `DEAD_LISTING` (listing `REMOVED`) > `PARSER_BROKEN` > `STALE` > `OK`;
  `reasons` lists every problem found, worst first.
- Stale = last success (or `createdAt` if never successful) older than 2x the **normal** `intervalHours`.
  Sale mode's hourly interval is ignored on purpose, so turning it on doesn't flag every item at once.
- "Needs attention" (`needsAttention`, the Health nav count) = any status other than `OK`, except a
  `DEAD_LISTING` whose item has `removalDismissed` (the user chose to keep it, so stop nagging).

## Compare groups (`compare.ts`)

- Cheapest considers only items that are in stock, `ACTIVE` and have a price; ties return all ids;
  no buyable item returns `null`.
- A group needs at least 2 distinct items. A group containing a Shein item must be all `CLOTHING`.

## Platform detection (`platform.ts`)

- Lazada: `lazada.co.th` and any subdomain (incl. short links `c.lazada.co.th`). Shopee: `shopee.co.th`
  and subdomains (`s.shopee.co.th`). Shein: only `th.shein.com` and `m.shein.com`, because `shein.com`
  hosts every country. Matching is on the parsed hostname, so lookalikes such as
  `lazada.co.th.evil.com` are rejected; only http(s) URLs are accepted.

## Validation limits

- Schedule (`schedule.ts`): interval 4-6 h; jitter whole seconds, `0 <= min <= max <= 900`; sale mode
  checks hourly, optionally until `saleModeUntil`. `scheduleProblem` returns one plain-English message
  per failed check, worded with the Settings form's labels ("Jitter 'from' must be less than or equal
  to 'to'."), because the form shows it verbatim.
- Alert rules (`alerts.ts`): `PERCENT_DROP` percent 1-90. New items start with `DEFAULT_ALERT_RULES`
  (target, all-time low, back in stock on; % drop 10% and price increase off).
- Snooze (`alerts.ts`): 1-365 whole days (`MAX_SNOOZE_DAYS`); the mock API and the snooze panel both
  import it from there.

## Backend ports

- The backend reimplements these rules as static helpers with the same texts and thresholds: platform
  detection in `domain/ProductUrls` (plus short-link hosts, resolved before detection), health and
  `needsAttention` in `item/HealthClassifier`. Change both sides together; the backend unit tests
  (`ProductUrlsTests`, `HealthClassifierTests`) mirror the frontend's `platform.test.ts` / `health.test.ts`.
- Deal verdict: `deal/DealAssessor` ports `assessDeal` (`DealAssessorTests` mirrors `pricing.test.ts` plus window,
  Bangkok-midnight and threshold-boundary cases). The arithmetic is deliberately done in `double` with
  `Math.round` (same half-up as JavaScript), and thresholds are compared on the 1-decimal rounded percent, so
  verdicts flip at exactly the same prices as the frontend; do not "fix" it to `BigDecimal`. Day buckets use the
  fixed UTC+7 offset, not `price-watcher.zone`. Input is the item's priced observations only (no-price checks are
  not history); `GET /api/deals` loads every item's history in one query (`findAllPriced`).
- Alert-rule list validation (`alert/AlertRuleServiceImpl`) and snooze validation (`ItemServiceImpl.snooze`) port
  `alertRulesProblem` and the mock's snooze check with the same messages, including the mock's
  `Unknown alert rule kind: undefined.` for a missing kind. Silencing for the alert engine:
  `WatchedItem.silencedAt(now)` = muted, or `snoozedUntil` strictly after now (an expired snooze silences nothing).
- Backend-only rules: alert semantics (PERCENT_DROP / PRICE_INCREASE vs the previous priced check, transition
  dedup, sold-out prices never alert, scraper-broken not silenced) are defined only in the backend — ALERTS.md.
- Backend-only rule: a listing becomes `PARSER_BROKEN` after 2 checks in a row find no price and `REMOVED` when
  the page reports the product gone; a later check with a price makes it `ACTIVE` again (CHECK_PIPELINE.md).
- Compare groups: `compare/CompareGroupView.Cheapest.of` ports `cheapestInGroup`; validation ports
  `compareGroupProblem` plus the mock's name/dedupe/unknown-item checks (`CompareGroupService` constants hold the
  texts).
- Schedule: `schedule/ScheduleServiceImpl` ports `scheduleProblem` with the same messages. Backend-only rule: sale
  mode switches itself off once `saleModeUntil` is not after now — `get()` then *reports* `saleMode: false,
  saleModeUntil: null` (nothing is written on read; the stored row keeps the old values until the next PUT), and
  sale mode with a null end stays on until switched off. The scheduler reads `ScheduleService.effective()`:
  `EffectiveSchedule(interval, jitterSecondsMin, jitterSecondsMax, saleMode)` with interval = 1 h while sale mode is
  active, else `intervalHours`; add a random jitter in [min, max] seconds per run. Health staleness keeps using the
  normal `intervalHours` (sale mode ignored).
