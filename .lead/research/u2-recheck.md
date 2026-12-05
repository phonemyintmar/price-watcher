# U2 independent re-check (static review, no build run)

Reviewed 2026-12-05 against `.lead/tasks/U2-items-core.md`, `api-contract.md`, docs/, backend/src, frontend `src/api/*`.
All paths relative to `/home/user/price-watcher`; code under `backend/src/main/java/com/pm/price_watcher/` is abbreviated `m/`.

## Verdict: SOUND, with a few small fixes recommended before U5/U6

Every requirement 1-8 in the brief is met in code. Requirement 9 (smoke test) is reported by the Worker but cannot be verified statically. Paths, enum names, DTO field names/nullability and error texts of the 11 U2 endpoints match what `HttpPriceWatcherApi.ts`, `endpoints.ts`, `types.ts` and the frontend mock expect. No blocking bug found.

## 1. Brief compliance and frontend contract

### Requirement checklist
| Req | Status | Evidence |
|---|---|---|
| 1 Platform detection + short hosts | OK | `m/domain/ProductUrls.java` (detectPlatform, SHORT_LINK_HOSTS = shp.ee, s.shopee.co.th, s.lazada.co.th, c.lazada.co.th); resolved first in `ItemServiceImpl.fetch` (`item/ItemServiceImpl.java` ~L218-240) |
| 2 ShortLinkResolver + HTTP impl, bounded, mockable | OK | `scrape/HttpShortLinkResolver.java`: GET, no auto-redirect, MAX_HOPS 5, 5 s timeouts, injectable `Hop`. Tests use fake hop. No SSRF: a request is only made while the host is in the short-link allow-list. |
| 3 Scraper interface + mock w/ probabilities | OK | `scrape/ProductScraper`, `MockProductScraper` (marked REPLACEMENT POINT), `MockScraperProperties` bound via `@ConfigurationPropertiesScan` (`PriceWatcherApplication`). |
| 4 Check pipeline + hook | OK | `item/ItemCheckServiceImpl.java`; `ItemCheckedEvent` published inside the tx via `publish(...)`. No alert code. |
| 5 Health classification | OK | `item/HealthClassifier.java` is a faithful port of `frontend/src/domain/health.ts` (order, texts, floor of hours, `number()` mimics JS). |
| 6 Endpoints #1-8,10,16,17,4,22 | OK | `web/ItemController.java`, `web/HealthController.java`. PATCH absent-vs-null via setter flag in `item/ItemUpdate.java`. DELETE cascades by DB FK (`schema.sql`). Default 5 rules on add (`ItemServiceImpl.defaultRules`, same order/enabled flags as frontend `DEFAULT_ALERT_RULES`). |
| 7 Service usable by bot | OK | `ItemService` returns records with string ids; `listWithLowestSeen`, `history`, `add(NewItem)`. |
| 8 Tests | OK (unverified run) | 61 tests claimed. `ItemApiTests` covers wire format, validation, 409 incl. null variant, PATCH, cascade, history, parser-broken, removed/keep, ScrapeException, health. |
| 9 Smoke + cleanup | Reported only | See Worker report. |

### Contract match (frontend client vs backend)
- Paths: `/api/items`, `/preview`, `/check`, `/{id}`, `/{id}/history`, `/{id}/health`, `/{id}/check`, `/{id}/keep`, `/api/health` all present with the right verbs (`ItemController`, `HealthController`). `POST /api/items/check` vs `/{id}` literal-path precedence is fine.
- JSON: ids are strings; instants ISO; enums by name; nulls always written; BigDecimal as plain number (`config/JacksonConfig.java`). `WatchedItem` field set equals `frontend/src/domain/types.ts` WatchedItem one for one (21 fields). `UrlPreview`, `PricePoint`, `ItemHealth{item,status,reasons}` also match.
- Errors: `ProblemDetail.detail` carries the message (`web/ApiExceptionHandler.java`); client reads `detail ?? message` (`HttpPriceWatcherApi.errorMessage`). Texts identical to mock: "Pick a size: ...", "You are already watching this item.", "Target price must be a positive amount in baht.", "Only removed listings can be kept.", "Item X not found.".
- Validation order in add (size, target, duplicate) matches the mock.
- History: query `from`/`to` bound as `Instant` (client sends `...000Z`, URL-encoded) works; inclusive, ascending, priced rows only, out-of-stock rows kept (contract says out-of-stock points are included).

### Gaps / bugs / mismatches (prioritised)

**M1 (medium) Short link that does not redirect is stored as the item URL.**
`HttpShortLinkResolver.resolve` returns the input unchanged when the response is not a 3xx (`HttpShortLinkResolver.java` ~L52-55; test `returnsTheLinkItselfWhenItDoesNotRedirect` locks it in). For `shp.ee` this is harmless (platform null -> 400 "Only Lazada..."), but `s.lazada.co.th`, `c.lazada.co.th`, `s.shopee.co.th` match the platform suffix rules, so `ItemServiceImpl.fetch` (L218+) detects LAZADA/SHOPEE, canonicalises the *short* url, scrapes it and saves an item whose `url` is `https://s.lazada.co.th/xyz`. Real short links that land on a JS/app-link page do exactly this. Fix: in `fetch`, after `resolve`, if `ProductUrls.isShortLink(url)` still holds, throw the same 400 "Could not open that short link. Paste the full product link instead." (and adjust the resolver test/doc).

**M2 (low-medium) Duplicate-add race gives 500.** `isWatched` pre-check then insert; two concurrent adds hit `uq_watched_item_url_variant` -> `DataIntegrityViolationException` -> generic 500 "Something went wrong" (`ApiExceptionHandler.handleUnexpected`). Telegram + web both add now, so plausible. Fix: map `DataIntegrityViolationException` on the unique constraint to `ConflictException` in `ItemServiceImpl.add` (or handler).

**M3 (low) Preview and add each scrape, so the mock price moves between them.** `MockProductScraper.scrape` advances the remembered walk on every call (`lastPrices.merge`), so the price shown in the Add dialog preview (and the suggested target computed from it) differs by up to 3% from the saved item's first price; with 2% probability the add's initial check finds no price or sold-out while the preview showed one. Cosmetic for a mock; consider "first visit returns base, preview does not advance the walk" or note in CHECK_PIPELINE.md.

**M4 (low) REMOVED listing + no-price result flips to ACTIVE.** `ItemCheckServiceImpl.record` (L~85) sets ACTIVE and clears `removalDismissed` for a returning listing *before* looking at the price, so a REMOVED item whose next check loads the page but finds no price becomes ACTIVE with streak 1 and `lastSuccessAt` unchanged. Probably should stay REMOVED until a price is found (mock never reports removed, so untested). CHECK_PIPELINE.md table says "price found -> ACTIVE (also recovers REMOVED)", which is not what the code does for the no-price case.

**M5 (low) No-price streak is not "in a row" across `ScrapeException`.** A ScrapeException check leaves `consecutive_no_price` untouched, so no-price, fetch error, no-price = PARSER_BROKEN. Arguably fine (fetch error says nothing about the parser); just document it. Docs already say "ScrapeException: status unchanged".

**M6 (info) Concurrent checks of the same item are unguarded.** No lock/`@Version`; scheduler (U5) and a manual "check now" can interleave, both reading the same `previous`. Low impact with mock; U5 should avoid it only for scheduler-vs-scheduler (as its brief says).

**M7 (info) Frontend rejects `shp.ee` before the backend sees it.** `frontend/src/features/items/AddItemDialog.tsx:31` calls `detectPlatform`, which has no shp.ee rule (`domain/platform.ts`). Backend accepts it; web users cannot use it (Telegram can). Already noted in RESUME.md; needs a lead decision since `frontend/` is frozen. `s.lazada.co.th` / `s.shopee.co.th` pass the client check.

**M8 (info) Controller has no param validation** (CLAUDE.md asks for "input validations whenever appropriate"): `id` is a free string (deliberately, to give 404), `PreviewRequest.url` nullable (handled in service -> 400). Acceptable; stated design.

No mismatch found in status codes: 400/404/409 as contract; 502 for unreadable page on preview/add is an extension (frontend treats any non-2xx as ApiError with `detail`, so fine) but 502 is absent from docs/API.md "Status meaning" list (see section 2).

## 2. docs/ vs code (U2 areas)

Mostly accurate; the Worker's docs describe the code well. Disagreements:

1. **CHECK_PIPELINE.md transitions table** says price-found "also recovers REMOVED" and nothing about REMOVED + no-price; code flips REMOVED to ACTIVE even without a price (M4). Either fix code or add a row.
2. **docs/API.md "Wire conventions" Errors** lists status meaning 400/404/409 only; the "Backend side" paragraph mentions 502 for preview/add but the contract list does not. Add 502 ("page could not be loaded") to the status list.
3. **docs/BACKEND.md "Tests" last bullet and "Running locally"** are Windows-environment specific: "Start the app from PowerShell, not the agent's Git Bash sandbox (Tomcat fails ... loopback connection)", `export JAVA_HOME=~/.jdks/openjdk-25.0.1`, "docker container `my-postgres`". This run is Linux/cloud (JDK 25 is now at `/usr/lib/jvm/java-25-openjdk-amd64`, Postgres not running, no docker per plan). Should be generalised in the final docs pass (U-final / E0). Same for DATABASE.md apply command (docker exec only).
4. **docs/BACKEND.md** says tests "use `@SpringBootTest @ActiveProfiles("local")` against the same local `price_watcher` db, so the local profile file and schema must exist" - true, but `backend/config/application-local.yaml` is absent in the repo checkout (gitignored; only `.example.yaml` exists), so every `@SpringBootTest` (`PriceWatcherApplicationTests`, `PersistenceMappingTests`, `ItemApiTests`) fails until E0 creates it. Docs are right; just an env prerequisite.
5. **CHECK_PIPELINE.md step 4** "scheme + host + path" omits "non-default port kept" (`ProductUrls.canonical`). Trivial.
6. **DATABASE.md** says the `UNIQUE NULLS NOT DISTINCT` constraint "backs the 409 rule"; the 409 is actually produced by the `isWatched` pre-check, and the constraint only catches races (which currently surface as 500, M2). Wording fix once M2 is addressed.
7. **docs/OVERVIEW.md** line "Talks to the backend only through an abstract API contract, which currently runs against an in-browser mock" - fine; no U2 disagreement.
8. CHECK_PIPELINE.md claims the `shortcut:` markers exist in `ItemServiceImpl.add` and `ItemCheckServiceImpl.check` - verified present.
9. CHECK_PIPELINE.md claims "`current` null for removed / not fetched" and "`previous` = latest observation before this check (may be a no-price row)" - the second part is only implied; see section 4.

DOMAIN_RULES.md "Backend ports" and API.md "Backend side" otherwise match code (string ids, 404 for non-numeric id, PATCH semantics, JacksonConfig behaviour).

## 3. Leftovers

- No debug code, `System.out`, `printStackTrace`, TODO/FIXME in `backend/` (grep clean).
- **Windows-specific, committed:** `backend/CLAUDE.md` L10-12 hold `/c/Users/Phone Myint/Desktop/code/AI/repos/price-watcher/backend` and `/c/Users/Phone Myint/.jdks/openjdk-25.0.1/bin/java` (pre-existing from project init, not from U2). Also in `.lead/RESUME.md`, `.lead/plan.md`, `.lead/research/backend-setup.md`, `.lead/tasks/U1-foundation.md`, `.lead/archive-frontend-run/research/frontend-setup.md` (internal notes; harmless). `docs/BACKEND.md` PowerShell/Git Bash/`~/.jdks` guidance (section 2.3). `backend/mvnw.cmd` is the standard wrapper, fine.
- **Secrets:** none committed. `application.yaml` has no credentials; `backend/config/application-local.yaml` is gitignored (verified `git check-ignore`) and absent; `application-local.example.yaml` holds dev defaults `postgres/postgres` and an empty Telegram token, which is acceptable for a local-dev template.
- `git diff --stat` shows `backend/mvnw` as modified with 0 line changes (mode bit only), plus `.lead/plan.md` modified (uncommitted resume edits). Decide whether to commit the mode change.
- `pom.xml` still has Initializr placeholders (`<name/>`, `<license/>`, `<developer/>`); cosmetic, pre-existing.
- `.claude/launch.json` only launches the frontend; fine.

## 4. Impact on U3-U6

Good foundations: string-id `ItemService`, numeric ids, `ItemCheckService.check(long)` own-tx per item, event published after the `item_alert_state` row is saved so a same-tx `@EventListener` sees a consistent managed entity, `PriceObservationRepository.findLowestInStockPerItem`, `findLatest`, `findPricedBetween`, `HealthClassifier` static.

Things that will bite:

1. **`ItemCheckedEvent.previous` is "latest observation", which may be a no-price row** (`ItemCheckServiceImpl.previous` uses `findLatest`, not latest priced). After a no-price check, the next event has `previous.price == null` and `previous.inStock` taken from an unreliable no-price scrape. U5's PERCENT_DROP / PRICE_INCREASE / BACK_IN_STOCK must therefore NOT rely on `event.previous`; they should use `item_alert_state.last_observed_price` / `last_in_stock` (which U2 never writes - U5 owns them, as DATABASE.md says) or a "latest priced observation" query. Consider adding that field/query now (small change) or documenting loudly in U5's brief.
2. **No streak count in the event.** Scraper-broken alert ("once per streak of >=2") must read `item_alert_state.consecutive_no_price` (same tx, managed entity) or compare `item.listingStatus == PARSER_BROKEN` with previous status; since PARSER_BROKEN stays set while the streak continues, U5 needs `scraper_broken_alerted` to dedup, as designed. Works, but the brief for U5 should say "read the state row, not the event".
3. **Event also fires for the initial check on add** (`previous == null`) and for `ScrapeException` / removed (`current == null`). U5 must handle null `current` (skip price rules; removed is not "scraper broken").
4. **Same-tx publish**: for sending use `@TransactionalEventListener(AFTER_COMMIT)`; any DB write in an AFTER_COMMIT handler needs `REQUIRES_NEW`. For add, the event fires inside `ItemServiceImpl.add`'s tx, so a later 409/500 in the same request would roll back both item and the pending notification (good).
5. **Scheduler (U5)**: `ItemServiceImpl.checkAll` already loops ids with own-tx checks and swallows failures, but then calls `healthAll()` (wasted for a scheduler). Scheduler should loop `findAllIds` + `ItemCheckService.check` itself or ItemService should expose an `ids()`/void variant. `ItemCheckService.check` throws `NotFoundException` for items deleted mid-run - catch it.
6. **Per-item concurrency** (M6): scheduler + manual check can race; ok for mock.
7. **U3**: `AlertRuleRepository`/entity exist with default rules created on add; PUT replace must keep `position` unique (`uq_alert_rule_item_position`) - delete-then-insert in one flush order (Hibernate flushes inserts before deletes) can violate it; use native delete + flush, or `deleteAllByItemId` with explicit flush. Not a U2 defect, but U2's design (JPA entities, native queries) makes it a likely trap. Snooze/mute columns already in `WatchedItem`.
8. **U4**: `HealthClassifier.classify` needs `intervalHours` from `ScheduleSettingsEntity` (`ItemServiceImpl.intervalHours()` `orElseThrow`); fine since schedule row is seeded. U4's schedule PUT validation will affect health reasons text (interval printed via `number()`).
9. **U6**: `ItemService.add(NewItem)` throws `ApiException`s with user-ready messages (reusable). `listWithLowestSeen` ignores out-of-stock prices (consistent with the all-time-low rule). `/history` can use `history(id, null, null)`; `Money.formatThb` in `domain/`. The `HISTORY_START/END` sentinels are internal. Item ids are numeric, but `ItemService` still takes `String` - Telegram must pass strings (non-numeric -> 404 message "Item abc not found." is fine for a bot).
10. **Test infra**: every DB test needs `config/application-local.yaml` + live Postgres with schema applied; U3-U6 tests will multiply this dependency. `ItemApiTests` `POST /api/items/check` also scrapes *all* rows already in the dev DB inside the rolled-back test tx (mocked scraper, so harmless, but pollutes if the dev DB holds real items). Consider a dedicated test schema/DB name or Testcontainers later (BACKEND.md explicitly chose not to).
