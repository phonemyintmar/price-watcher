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
