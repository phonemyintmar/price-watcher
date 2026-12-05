package com.pm.price_watcher.item;

import com.pm.price_watcher.domain.HealthStatus;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Money;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Item health, ported exactly from the frontend's {@code domain/health.ts} (texts included; GET /api/health and
 * GET /api/items/{id}/health both use it). Worst status wins: DEAD_LISTING > PARSER_BROKEN > STALE > OK.
 */
public final class HealthClassifier {

	/** An item is stale when its last success is older than this many normal check intervals. */
	public static final int STALE_AFTER_INTERVALS = 2;
	private static final long HOUR_MS = 3_600_000;

	private HealthClassifier() {
	}

	/**
	 * @param intervalHours the normal schedule interval; sale mode is ignored on purpose, so switching it on does not
	 *                      flag every item at once
	 */
	public static ItemHealth classify(WatchedItem item, double intervalHours, Instant now) {
		List<String> reasons = new ArrayList<>();
		HealthStatus status = HealthStatus.OK;

		Instant since = item.lastSuccessAt() != null ? item.lastSuccessAt() : item.createdAt();
		long ageMs = Duration.between(since, now).toMillis();
		if (ageMs > STALE_AFTER_INTERVALS * intervalHours * HOUR_MS) {
			long ageHours = Math.floorDiv(ageMs, HOUR_MS);
			status = HealthStatus.STALE;
			reasons.add(item.lastSuccessAt() != null
					? "Last successful check was " + ageHours + "h ago (expected every " + number(intervalHours) + "h)."
					: "Never checked successfully since it was added " + ageHours + "h ago.");
			if (item.lastError() != null && item.listingStatus() == ListingStatus.ACTIVE) {
				reasons.add("Last error: " + item.lastError());
			}
		}
		if (item.listingStatus() == ListingStatus.PARSER_BROKEN) {
			status = HealthStatus.PARSER_BROKEN;
			reasons.addFirst("Page could not be read" + (item.lastError() != null ? ": " + item.lastError() : "."));
		}
		if (item.listingStatus() == ListingStatus.REMOVED) {
			status = HealthStatus.DEAD_LISTING;
			String lastPrice = item.currentPrice() == null ? "" : " Last known price " + Money.formatThb(item.currentPrice()) + ".";
			reasons.addFirst("Listing was removed or is no longer available." + lastPrice);
		}
		return new ItemHealth(item, status, reasons);
	}

	/** Counted in the Health nav badge: any problem, except removed listings the user chose to keep. */
	public static boolean needsAttention(ItemHealth health) {
		return health.status() != HealthStatus.OK
				&& !(health.status() == HealthStatus.DEAD_LISTING && health.item().removalDismissed());
	}

	/** Like JavaScript's number-to-string: 5 -> "5", 4.5 -> "4.5". */
	private static String number(double value) {
		return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
	}
}
