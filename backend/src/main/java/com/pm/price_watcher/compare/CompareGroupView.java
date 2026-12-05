package com.pm.price_watcher.compare;

import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** A compare group with its cheapest buyable offer, derived on every read (contract type CompareGroupView). */
public record CompareGroupView(String id, String name, List<String> itemIds, @Nullable Cheapest cheapest) {

	/** Lowest price among the group's buyable items and every item at that price (in group order). */
	public record Cheapest(BigDecimal price, List<String> itemIds) {

		/**
		 * Port of the frontend's cheapestInGroup: only items with a price, in stock and ACTIVE count; ties list every
		 * id; null when none can be bought.
		 */
		public static @Nullable Cheapest of(List<WatchedItem> items) {
			BigDecimal best = null;
			List<String> ids = new ArrayList<>();
			for (WatchedItem item : items) {
				BigDecimal price = item.currentPrice();
				if (price == null || !item.inStock() || item.listingStatus() != ListingStatus.ACTIVE) {
					continue;
				}
				int cmp = best == null ? -1 : price.compareTo(best);
				if (cmp < 0) {
					best = price;
					ids.clear();
				}
				if (cmp <= 0) {
					ids.add(item.id());
				}
			}
			return best == null ? null : new Cheapest(best, List.copyOf(ids));
		}
	}
}
