# U2b — U2 follow-up fixes (from independent re-check)

Source: .lead/research/u2-recheck.md (full detail + file refs).

## Brief
Fix in backend:
1. Short links that do not redirect (s.lazada.co.th, c.lazada.co.th, s.shopee.co.th, shp.ee) must not be saved as the item URL. If after resolution the URL is still a short-link host, reject with the existing 400 "Could not open that short link…" error (same shape as today's short-link failure).
2. Duplicate-add race: unique-constraint violation on add must map to the existing 409 duplicate response, not 500.
3. REMOVED listing flipping to ACTIVE on a no-price check: make code and docs/CHECK_PIPELINE.md agree. Lead decision: a REMOVED listing only returns to ACTIVE when a check actually yields a price; a no-price check leaves it REMOVED.
4. Add tests for 1–3.
Do not change public API shapes. Run `bash mvnw -B clean verify` (see .lead/research/env-linux.md).
/document-changes should also record the Linux setup (JDK 25 path, PG16 cluster start, `bash mvnw`) alongside the existing Windows notes in docs, and add 502 to API.md status list if the code returns it.

## Worker report

Status: **done** (2026-12-05). Not committed (lead commits).

### Code changes (backend/src/main/java/com/pm/price_watcher/)
- `item/ItemServiceImpl.java`
  - Fix 1 (M1): in `fetch`, after `shortLinks.resolve`, if `ProductUrls.isShortLink(url)` still holds, throw the
    existing 400 "Could not open that short link. Paste the full product link instead." (now constant
    `SHORT_LINK_FAILED`, shared with the ShortLinkException path). Done in `fetch` (the shared caller) so any
    `ShortLinkResolver` impl is covered; `HttpShortLinkResolver` behaviour unchanged (its "returns itself when
    no redirect" test still holds).
  - Fix 2 (M2): `items.save(item)` (IDENTITY id -> immediate INSERT) wrapped; a `DataIntegrityViolationException`
    whose cause is Hibernate `ConstraintViolationException` on `uq_watched_item_url_variant` becomes the same
    `ConflictException` 409 "You are already watching this item." (constant `DUPLICATE`). Other integrity
    errors rethrow (still 500). Service-level, so the Telegram bot gets it too.
- `item/ItemCheckServiceImpl.java` — Fix 3 (M4): removed the pre-price "REMOVED -> ACTIVE" flip. Now a REMOVED
  listing returns to ACTIVE (and `removalDismissed` resets) only in the price-found branch; a no-price check
  records the observation/streak/lastError but leaves it REMOVED and never sets PARSER_BROKEN while REMOVED.
  Class Javadoc updated.
- `scrape/ShortLinkResolver.java` — Javadoc `@return` now says the url may still be a short link; caller rejects.

### Tests (backend/src/test/java/com/pm/price_watcher/item/ItemApiTests.java)
- `shortLinkThatDoesNotRedirectIsRejectedNotSaved` — resolver mock returns `https://s.lazada.co.th/s.abc`
  unchanged; add and preview both 400 with the short-link message; nothing saved.
- `duplicateAddRaceIsAConflictNotAServerError` — `@MockitoSpyBean WatchedItemRepository` stubs `isWatched`
  -> false to simulate the race; second add hits the unique constraint -> 409 with the duplicate message.
- `removedListingStaysRemovedUntilAPriceIsFound` — removed + kept, then 2 no-price checks stay REMOVED /
  DEAD_LISTING / removalDismissed=true; a priced check -> ACTIVE, removalDismissed=false, lastError null.
- All in the class's `@Transactional` rollback; dev DB `watched_item` count 0 after the run.

### Verification
`cd backend && JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 bash mvnw -B clean verify` -> BUILD SUCCESS,
64 tests (was 61), 0 failures/errors/skips. ItemApiTests 15.

### Docs (/document-changes ran)
- `docs/CHECK_PIPELINE.md` — step 2: still-short-host after resolution -> 400 and why; step 4: non-default
  port kept; add paragraph: race on unique constraint -> 409; transitions table: REMOVED only left via a
  price, no-price leaves it REMOVED; note that ScrapeException does not reset the no-price streak (M5).
- `docs/API.md` — status list now includes 502 (page could not be loaded; preview/add only).
- `docs/DATABASE.md` — schema apply command for Linux (psql -f) alongside docker; unique constraint wording
  (pre-check gives 409, constraint catches races and is mapped to 409).
- `docs/BACKEND.md` — Running locally: Linux PG16 cluster (`pg_ctlcluster 16 main start`), JDK 25 path
  `/usr/lib/jvm/java-25-openjdk-amd64`, `bash mvnw`; PowerShell note marked Windows-only.
- Not documented (deliberately): test spy technique (test-local), M3/M6-M8 (out of scope of this brief).

### Notes / concerns
- `backend/CLAUDE.md` still has Windows absolute paths (pre-existing; left untouched per Change Scope Policy).
- REMOVED + no-price sets `lastError = "Price element not found on page."` (latest check outcome); health still
  DEAD_LISTING since REMOVED wins. Lead may prefer keeping "Listing not found (404)." — one-line change.
