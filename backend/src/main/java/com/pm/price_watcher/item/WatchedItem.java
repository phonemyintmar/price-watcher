package com.pm.price_watcher.item;

import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.persistence.WatchedItemEntity;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Instant;

/** API/service view of a watched item (contract type WatchedItem). Prices in baht; id is the DB id as a string. */
public record WatchedItem(String id, Platform platform, String url, String title, @Nullable String imageUrl,
		@Nullable String shop, ItemCategory category, @Nullable String variant, @Nullable BigDecimal currentPrice,
		@Nullable BigDecimal originalPrice, @Nullable BigDecimal targetPrice, boolean inStock, ListingStatus listingStatus,
		boolean removalDismissed, String notes, @Nullable Instant lastCheckedAt, @Nullable Instant lastSuccessAt,
		@Nullable String lastError, @Nullable Instant snoozedUntil, boolean muted, Instant createdAt) {

	public static WatchedItem from(WatchedItemEntity e) {
		return new WatchedItem(String.valueOf(e.getId()), e.getPlatform(), e.getUrl(), e.getTitle(), e.getImageUrl(),
				e.getShop(), e.getCategory(), e.getVariant(), e.getCurrentPrice(), e.getOriginalPrice(), e.getTargetPrice(),
				e.isInStock(), e.getListingStatus(), e.isRemovalDismissed(), e.getNotes(), e.getLastCheckedAt(),
				e.getLastSuccessAt(), e.getLastError(), e.getSnoozedUntil(), e.isMuted(), e.getCreatedAt());
	}

	/** Whether alerts are silenced at {@code now}: muted, or snoozed until a later time (an expired snooze silences nothing). */
	public boolean silencedAt(Instant now) {
		return muted || (snoozedUntil != null && snoozedUntil.isAfter(now));
	}
}
