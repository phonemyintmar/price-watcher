package com.pm.price_watcher.item;

import com.pm.price_watcher.persistence.PriceObservationEntity;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Published (Spring application event, inside the check's transaction) after every check of an item, including the
 * initial check when it is added. The alert engine subscribes to this; the check pipeline itself never alerts.
 *
 * @param itemId   checked item
 * @param previous the item's latest observation before this check; null if it never had one (e.g. initial check)
 * @param current  the observation this check recorded; null when nothing was recorded (listing removed or the page
 *                 could not be fetched). Its price is null when the page loaded but no price was found.
 * @param item     the item after the check (price, stock, listing status, target, mute/snooze)
 */
public record ItemCheckedEvent(long itemId, @Nullable Observation previous, @Nullable Observation current,
		WatchedItem item) {

	/** One recorded check result; price null = no price found. */
	public record Observation(Instant observedAt, @Nullable BigDecimal price, boolean inStock) {

		static Observation from(PriceObservationEntity o) {
			return new Observation(o.getObservedAt(), o.getPrice(), o.isInStock());
		}
	}
}
