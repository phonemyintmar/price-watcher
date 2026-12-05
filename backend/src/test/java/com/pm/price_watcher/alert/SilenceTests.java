package com.pm.price_watcher.alert;

import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** WatchedItem.silencedAt: what the alert engine uses to hold back price alerts. */
class SilenceTests {

	private static final Instant NOW = Instant.parse("2026-12-05T05:00:00Z");

	@Test
	void mutedOrSnoozedIntoTheFutureSilences() {
		assertThat(item(false, null).silencedAt(NOW)).isFalse();
		assertThat(item(true, null).silencedAt(NOW)).isTrue();
		assertThat(item(false, NOW.plusMillis(1)).silencedAt(NOW)).isTrue();
		assertThat(item(false, NOW).silencedAt(NOW)).isFalse(); // a snooze ending now has expired
		assertThat(item(false, NOW.minusSeconds(60)).silencedAt(NOW)).isFalse();
		assertThat(item(true, NOW.minusSeconds(60)).silencedAt(NOW)).isTrue();
	}

	private static WatchedItem item(boolean muted, @Nullable Instant snoozedUntil) {
		return new WatchedItem("1", Platform.SHOPEE, "https://shopee.co.th/x", "X", null, null, ItemCategory.OTHER, null,
				null, null, null, true, ListingStatus.ACTIVE, false, "", null, null, null, snoozedUntil, muted, NOW);
	}
}
