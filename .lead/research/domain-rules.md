# Domain rules research (backend port guide)

Paths relative to repo root. FE = `frontend/src`. Docs: `docs/DOMAIN_RULES.md` (DR), `docs/API.md`, `docs/OVERVIEW.md`.
Docs say "Pure functions in `frontend/src/domain/`; the mock API uses them; backend must reproduce them."

## 1+2. Rules and where they live in code

### Enums / types (`FE/domain/types.ts`)
- Platform LAZADA|SHOPEE|SHEIN (l5). ItemCategory CLOTHING|ELECTRONICS|HOME|BEAUTY|OTHER (l10). ListingStatus ACTIVE|REMOVED|PARSER_BROKEN (l12).
- WatchedItem fields l14-42: id, platform, url, title, imageUrl, shop, category, variant, currentPrice(null until 1st success), originalPrice, targetPrice, inStock, listingStatus, removalDismissed, notes, lastCheckedAt, lastSuccessAt, lastError, snoozedUntil, muted, createdAt.
- PricePoint {timestamp, price, inStock} l44. PriceLow {price,timestamp}.
- DealVerdict REAL_DEAL|NORMAL|PRICIER_THAN_USUAL|FAKE_DISCOUNT|INSUFFICIENT_DATA (l64). DealAssessment l71-85 (itemId, verdict, currentPrice, median30d, low30d, allTimeLow, percentVsMedian, advertisedDiscountPercent, explanation).
- CompareGroup/CompareGroupView{cheapest:{price,itemIds[]}|null} l87-102. HealthStatus OK|STALE|PARSER_BROKEN|DEAD_LISTING; ItemHealth{item,status,reasons[]} l104-110.
- SessionStatus LOGGED_IN|EXPIRED|NOT_LOGGED_IN|LOGIN_IN_PROGRESS; PlatformSession{platform,status,lastVerifiedAt,accountLabel} l112-120.
- ScheduleSettings{intervalHours, jitterSecondsMin, jitterSecondsMax, saleMode, saleModeUntil} l122-132.
- UrlPreview, NewItemInput, ItemUpdate, HistoryRange, CompareGroupInput, ApiError(status,message): `FE/api/PriceWatcherApi.ts` l15-62.

### Alert rules (`FE/domain/alerts.ts`, `types.ts` l55-62)
Discriminated union on `kind`, each with `enabled:boolean`:
| kind | params | UI description (`FE/features/alerts/AlertRulesPanel.tsx` l9-29) |
|---|---|---|
| AT_OR_BELOW_TARGET | - | "When the price is X or less." Uses item.targetPrice; "Set a target price first, or this never fires." (null target => never fires) |
| PERCENT_DROP | percent 1..90 (MIN/MAX_DROP_PERCENT l10-11) | label by percent; multiple allowed; UI "add" defaults 20 (l145) |
| ALL_TIME_LOW | - | "When the price beats its lowest ever." |
| BACK_IN_STOCK | - | "When a sold-out item or size is available again." |
| PRICE_INCREASE | - | "When the price rises, so you can buy before it climbs more." |
- DEFAULT_ALERT_RULES (l16-22): target ON, PERCENT_DROP 10 OFF, ALL_TIME_LOW ON, BACK_IN_STOCK ON, PRICE_INCREASE OFF. Applied at addItem (`FE/api/mock/MockPriceWatcherApi.ts` l207).
- Validation `alertRulesProblem` (l25-36): must be array; kind in the 5; `enabled` boolean; PERCENT_DROP percent finite number 1..90 inclusive. Messages l28,29,32. Errors -> 400.
- PUT replaces whole list (mock l269-277); several rules of one kind allowed (seed item-13 has PERCENT_DROP 20 and 35 + BACK_IN_STOCK off, seed.ts l83-87). GET returns [] if none stored (mock l265). No uniqueness constraint.
- UI shows a row for every kind (missing ones appended disabled, AlertRulesPanel l31-35) - purely client side.
- IMPORTANT: PERCENT_DROP and PRICE_INCREASE semantics (percent relative to WHAT: previous price? 30-day median? last alert price?) are NOT defined anywhere in docs or code. Backend engineer must decide (suggest: vs previous recorded in-stock price). ALL_TIME_LOW definition = `allTimeLow()` (below).

### Snooze / mute (`alerts.ts` l13, mock l279-307, `FE/features/alerts/snooze.ts` l12-14)
- MAX_SNOOZE_DAYS = 365; snooze days must be integer 1..365 else 400 "Snooze for 1 to 365 whole days." (mock l284-286). `snoozedUntil = now + days*86400000ms` (ISO instant) (l287).
- mute sets muted=true (indefinite). unmute sets muted=false AND snoozedUntil=null (l300-307).
- Snooze active only if snoozedUntil > now; expired snooze silences nothing (snooze.ts l11-14). Mute and snooze are independent fields; both silence alerts. Snooze after mute does not clear muted. Snooze preset buttons in SnoozePanel.tsx l68-75 (presets not seen, UI-only).
- Semantic: alerts "silenced" - frontend never says whether rules still evaluate; backend should still record state (see dedup) but not deliver.

### Price stats & deal (`FE/domain/pricing.ts`; DR "Price stats")
- Constants l4-14: window 30d, MIN_DAYS_FOR_VERDICT 7, REAL_DEAL 10, PRICIER 10, FAKE advertised >=30, fake max below median <5.
- Only in-stock points count (l39-46, l30). Window: `t > now-30d && t <= now` (strict lower bound, l43).
- allTimeLow l28-37: min in-stock price over WHOLE history; tie -> latest timestamp (`>`). low30d = same over window (l48).
- Daily closes l53-62: bucket = floor((t + 7h)/86400000) (Bangkok day); last point of day (t >= seen) wins. median l64-69: standard median, even count = mean of two middle. `days` = number of distinct buckets (l85).
- percentVsMedian = round1((price-median)/median*100), round1 = round to 1 decimal (l76,87). advertisedDiscountPercent = round1((orig-price)/orig*100) only if originalPrice>price (l88-91); else null.
- Verdict order (l102-139): price==null -> INSUFFICIENT_DATA "No price has been fetched yet."; median null or days<7 -> INSUFFICIENT_DATA "Only N day(s) of price history in the last 30 days; need 7 to judge."; percentVsMedian <= -10 -> REAL_DEAL; advertised>=30 AND percentVsMedian > -5 -> FAKE_DISCOUNT; percentVsMedian > 10 -> PRICIER_THAN_USUAL; else NORMAL. diff = abs(round(percentVsMedian)). Explanation strings l117,127-129,134-136,139 (formatThb: "฿" + en-US grouping, max 2 decimals). FAKE "vs" text: `percentVsMedian>0 && diff>0 ? "N% above" : "about the same as"` (l125).
- Note: low30d/median ignore the current price unless it's in history. allTimeLow includes only in-stock points, entire history.
- GET /api/deals returns one per item (mock l256-258).

### Health (`FE/domain/health.ts`; DR "Health")
- STALE_AFTER_INTERVALS = 2. age = now - (lastSuccessAt ?? createdAt); STALE if age > 2*intervalHours*3600000 (strict >). Uses normal interval, not sale mode.
- Reasons: stale: `Last successful check was {floor(h)}h ago (expected every {n}h).` or `Never checked successfully since it was added {h}h ago.`; plus `Last error: ...` if lastError && listingStatus==ACTIVE (l28).
- PARSER_BROKEN: status overrides STALE; reason unshifted `Page could not be read: {lastError}` or `.` (l30-33). REMOVED: status DEAD_LISTING (wins over all), reason unshifted `Listing was removed or is no longer available. Last known price ฿X.` (l34-38). So order of reasons: dead, parser, stale parts.
- needsAttention (l43-45): status != OK AND NOT (DEAD_LISTING && removalDismissed). Used for Health nav count.
- keep: POST /items/{id}/keep -> 409 "Only removed listings can be kept." unless REMOVED; sets removalDismissed=true (mock l386-393). Delete = normal DELETE.
- `PARSER_BROKEN` is a ListingStatus on the item (stored), not computed. Who sets it is NOT in the frontend (seed only). The mock check (l358-376): REMOVED -> lastError "Listing not found (404)."; PARSER_BROKEN -> lastError ??= "Price element not found on page."; else lastSuccessAt=now, lastError=null, 30% chance price*(0.92..1.08), append history point (only if currentPrice != null). lastCheckedAt always set. Mock check never transitions listingStatus - backend must define transitions (incl. "no price twice in a row").

### Compare groups (`FE/domain/compare.ts`; DR)
- cheapest (l6-15): skip price null, !inStock, listingStatus != ACTIVE; ties -> all ids in encounter order; none -> null.
- problem (l18-26): <2 distinct ids -> "A compare group needs at least 2 different items."; any SHEIN and any non-CLOTHING -> "Shein items can only be compared with other clothing items."
- Mock input validation l315-322: name trimmed non-empty ("Give the compare group a name."), ids de-duplicated, unknown item id -> 404, problems -> 400. Deleting item removes it from groups (l230) - groups may thus end with <2 items (no re-validation). Create/PUT/DELETE; link/unlink = PUT.

### Platform detection (`FE/domain/platform.ts`)
- trim; if no scheme (`/^[a-z][a-z\d+.-]*:/i`) prepend `https://`; parse; protocol http/https only; host lowercased, leading `www.` stripped. LAZADA: host == lazada.co.th or endsWith `.lazada.co.th`; SHOPEE: shopee.co.th likewise; SHEIN: exactly `th.shein.com` or `m.shein.com` (after www strip, so www.th.shein.com ok). Else null. Short links covered only by subdomain rule (c.lazada.co.th, s.shopee.co.th). `shp.ee`, `s.lazada.co.th` (plan.md AC4) - s.lazada.co.th matches via subdomain; `shp.ee` is NOT supported by detectPlatform (needs resolver first).
- Unsupported -> 400 "Only Lazada, Shopee and Shein Thailand product links are supported." (mock l129).

### Add item / update validation (mock l169-222, l449-453)
- fakePreview canonicalises url = origin + pathname (query dropped, l131). Shein: variant required and must be in variantOptions (mock list XS,S,M,L,XL, but seed variants are like "M / Black" - mock inconsistency) else 400 `Pick a size: ...`.
- targetPrice null/undefined OK else finite and > 0 else 400 "Target price must be a positive amount in baht."
- Duplicate (same canonical url AND same variant) -> 409 "You are already watching this item."
- New item: listingStatus ACTIVE, removalDismissed false, notes '' default, lastCheckedAt=lastSuccessAt=createdAt=now, first history point = preview price/stock (empty history if price null), default alert rules. Shein category forced CLOTHING (mock l139-146).
- PATCH only targetPrice/notes (variant/url immutable). 404 unknown ids -> "Item X not found."
- History GET ?from&to inclusive both ends (l236-245).

### Schedule (`FE/domain/schedule.ts`)
- interval finite, 4..6 inclusive (not required integer: fractional allowed); jitter min/max integers, min>=0, max>=min, max<=900; saleModeUntil if non-null must parse as date. Messages l13,16-20 (exact strings, shown verbatim in UI). SALE_MODE_INTERVAL_HOURS=1.
- Seed default: interval 5, jitter 30..300, saleMode false, until null (seed l134).
- API.md l46-47: saleModeUntil = end of chosen day in browser tz, null whenever saleMode false. Server-side expiry of saleMode (auto-off after saleModeUntil) is described in types l130 but NOT implemented in the mock/scheduleProblem - backend should treat sale mode as inactive once saleModeUntil < now. Not validated: saleMode=false with non-null until, past until.

### Sessions
- listSessions / startLogin (-> LOGIN_IN_PROGRESS) / verifySession (mock l395-431). Mock settles to LOGGED_IN after 5s (MOCK_LOGIN_DURATION_MS), sets lastVerifiedAt, accountLabel ??= "Mock <platform> account". Unknown platform -> 404. Settings page polls GET /api/sessions every 2s while LOGIN_IN_PROGRESS (API.md l43-45). Seed: LAZADA LOGGED_IN "Family Lazada account", SHOPEE EXPIRED, SHEIN NOT_LOGGED_IN. Account labels are shared "Family ..." accounts (backend browser profile, not per user).

### Wire conventions (docs/API.md l25-47)
UPPER_CASE enums; ISO-8601 Instant; prices plain numbers; errors ProblemDetail `detail` or `message`; 400 invalid, 404 unknown, 409 conflict. Endpoint table l53-82 (source of truth `FE/api/endpoints.ts`). Health includes full item; GET /items/{id}/health must classify identically to /health.

## Docs vs code disagreements / code-only rules
- DR says 30-day median "fewer than 7 distinct days" - code counts Bangkok-day buckets of in-stock points in window (consistent). Strict-vs-inclusive details only in code: window `t > now-30d`; stale uses strict `>`; REAL_DEAL `<= -10`; PRICIER `> 10`; FAKE needs `> -5` (not "less than 5% below" in float edge terms, same).
- Code-only: round1 rounding of percents (compare thresholds are on rounded value); explanation strings; reasons ordering; dead listing beats parser-broken; STALE reason adds lastError only when ACTIVE; Shein www stripping; scheme auto-prefix; URL canonicalisation drops query; 409 duplicate semantics; positive target; group name trim and dedupe; unmute clears snooze; groups not revalidated on item delete.
- Docs say "Alert rules: percent 1-90" but not semantics of any rule; code also lacks them (no evaluation engine exists in FE).
- DR: "Health ... DEAD_LISTING > PARSER_BROKEN > STALE" matches code.
- API.md says seed "121 daily price points each"; code SEED_HISTORY_DAYS=120 loop 120..0 = 121 points: consistent. Seed history is daily; current price forced at daysAgo=0.
- Types comment l130 (sale mode auto-off after until) not enforced anywhere.
- Mock Shein variant list (XS..XL) disagrees with seed variants "M / Black", "S", "L / Cream".

## 3. Seed data (`FE/api/mock/seed.ts`)
- 13 items (l59-89), item ids `item-1..13`, group ids group-1/2, nextId start 100. Deterministic PRNG mulberry32(1111). History: 121 daily points ending at lastSuccess (default 2h ago); price = round(base * (1 +- 2% noise) * (1 - discount)); discount = saleDepth on double-day (month==day, Bangkok date), saleDepth/2 on 25th; last point = `current`; last `outOfStockPoints` points inStock=false.
- Scenarios: 1 real deal (Lazada AirPods), 2 Shopee AirPods, 3 fake discount (Xiaomi, orig 15990 vs usual 8990), 4 Laneige, 5-7 oversized tee across Shein/Shopee/Lazada (Shein variant "M / Black"), 8 Shein skirt out of stock (4 points), 9 PARSER_BROKEN (72h ago), 10 stale (30h, timeout), 11 REMOVED (120h, 1 OOS point), 12 snoozed 3 days + notes, 13 muted with custom rules (two PERCENT_DROP). Groups: "AirPods Pro 2" [1,2]; "Black oversized tee (M)" [5,6,7]. Sessions (3) and schedule as above. Items 6/7 share urls pattern; imageUrl null; shop set.
- Useful as dev seed for DB: yes, small and covers every status; relative-to-now timestamps so generate at startup (profile-gated SQL/Java seeder, not static SQL). Alert rules per item stored as list (seed item-13 shows multi PERCENT_DROP). No alert log / users in seed.

## 4. Mapping the user's 4 rules
Frontend has NO alert evaluation, NO alert log/history, NO "last fired", NO notification endpoint (grep for fired/log/notif found nothing). Only rule configuration + snooze/mute fields. Mock `check()` never evaluates rules. De-dup semantics are undefined anywhere.
(a) price <= target: EXISTS = AT_OR_BELOW_TARGET (enabled by default; needs targetPrice; "or less" => `<=`).
(b) lowest ever seen: EXISTS = ALL_TIME_LOW ("beats its lowest ever" -> strictly lower than previous allTimeLow; allTimeLow ignores OOS points). Needs dedup: fire only when new price < prior all-time low (a repeat at equal price shouldn't re-fire).
(c) back in stock: EXISTS = BACK_IN_STOCK ("sold-out item or size is available again": prior inStock=false -> now true).
(d) scraper broken (no price twice in a row -> message owner): MISSING as a rule. FE models it as item health: listingStatus PARSER_BROKEN -> HealthStatus PARSER_BROKEN ("Can't read page", `HEALTH_LABEL` `FE/ui/labels.ts` l9-14), plus STALE. Not a per-item AlertRule kind and not in the rule union; implement as a built-in owner notification (consecutive-failure counter, e.g. new column) that also flips listingStatus to PARSER_BROKEN; do not add to `AlertRule` union unless FE types change (FE alertRulesProblem rejects unknown kinds -> 400, so adding a kind would need FE change).
Extra FE rules not in user's list: PERCENT_DROP (1-90, repeatable), PRICE_INCREASE. Backend must accept/store them (round-trip) even if engine implementation of them is basic.
Silencing: muted or active snooze must suppress delivery of (a)-(c); (d) is arguably owner/system alert (decision needed). Dedup suggestion (design, not in FE): track last alerted state per rule/item (e.g. last_alerted_price, last in_stock state, last_alerted_low) so (a) fires on crossing (or on each new lower price), (b) only when new low, (c) only on false->true transition, (d) only once per failure streak.

## 5. Telegram / users / owner
- Docs/FE contain nothing about Telegram, chat ids, users, auth or owner. Only: OVERVIEW.md l4 "for a small group of people"; session labels "Family Lazada account"; seed note "For mum, wait for 12.12". No login/user model in API (no auth endpoints, no per-user items; all endpoints are global). `.lead/plan.md` (prior orchestration notes): Telegram bot long polling, mocked token, separate command handler interface, commands /add /show /list /remove /history, "message owner" for scraper-broken, notifier interface; frontend plan archive line 4: "Telegram bot" later.
- Implication: single shared watchlist, no per-user ownership in API; "owner" and chat id(s) must come from backend config (e.g. configured owner chat id; optional allow-list for group). Open question whether alerts for (a)-(c) go to owner only or all configured chats; and items added via bot have no owner field in WatchedItem.

## Risks / open questions
1. PERCENT_DROP / PRICE_INCREASE semantics undefined. 2. No alert history/dedup model - design from scratch (maybe `alert_log` table, not exposed to FE). 3. Who/when listingStatus changes (REMOVED on 404, PARSER_BROKEN after 2 failures) undefined. 4. Sale-mode expiry enforcement. 5. Short link `shp.ee` needs resolver before detectPlatform. 6. Shein variant validation vs real option list. 7. Item check with price missing: mock only appends history when currentPrice != null; define "no price" = scrape returned null price.
