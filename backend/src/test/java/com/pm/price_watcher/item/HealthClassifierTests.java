package com.pm.price_watcher.item;

import com.pm.price_watcher.domain.HealthStatus;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Platform;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Mirrors the frontend's health.test.ts: statuses, priority and exact reason texts. */
class HealthClassifierTests {

	private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

	@Test
	void recentSuccessIsOk() {
		ItemHealth health = classify(item(ListingStatus.ACTIVE, hoursAgo(9), null, null), 5);
		assertThat(health.status()).isEqualTo(HealthStatus.OK);
		assertThat(health.reasons()).isEmpty();
	}

	@Test
	void staleOnlyAfterMoreThanTwoIntervals() {
		assertThat(classify(item(ListingStatus.ACTIVE, hoursAgo(10), null, null), 5).status()).isEqualTo(HealthStatus.OK);
		ItemHealth stale = classify(item(ListingStatus.ACTIVE, NOW.minus(Duration.ofHours(10).plusMillis(1)), "Timed out.", null), 5);
		assertThat(stale.status()).isEqualTo(HealthStatus.STALE);
		assertThat(stale.reasons()).containsExactly(
				"Last successful check was 10h ago (expected every 5h).", "Last error: Timed out.");
	}

	@Test
	void fractionalIntervalPrintedLikeJavaScript() {
		ItemHealth stale = classify(item(ListingStatus.ACTIVE, hoursAgo(30), null, null), 4.5);
		assertThat(stale.reasons()).containsExactly("Last successful check was 30h ago (expected every 4.5h).");
	}

	@Test
	void neverSucceededUsesCreatedAt() {
		ItemHealth stale = classify(item(ListingStatus.ACTIVE, null, null, null), 5);
		assertThat(stale.status()).isEqualTo(HealthStatus.STALE);
		assertThat(stale.reasons()).containsExactly("Never checked successfully since it was added 48h ago.");
	}

	@Test
	void parserBrokenBeatsStaleAndLeadsReasons() {
		ItemHealth health = classify(item(ListingStatus.PARSER_BROKEN, hoursAgo(72), "Price element not found on page.", null), 5);
		assertThat(health.status()).isEqualTo(HealthStatus.PARSER_BROKEN);
		assertThat(health.reasons()).containsExactly("Page could not be read: Price element not found on page.",
				"Last successful check was 72h ago (expected every 5h).");
		assertThat(classify(item(ListingStatus.PARSER_BROKEN, hoursAgo(1), null, null), 5).reasons())
				.containsExactly("Page could not be read.");
	}

	@Test
	void deadListingBeatsEverythingAndShowsLastPrice() {
		ItemHealth health = classify(item(ListingStatus.REMOVED, hoursAgo(120), "Listing not found (404).", new BigDecimal("1290.50")), 5);
		assertThat(health.status()).isEqualTo(HealthStatus.DEAD_LISTING);
		assertThat(health.reasons()).containsExactly("Listing was removed or is no longer available. Last known price ฿1,290.5.",
				"Last successful check was 120h ago (expected every 5h).");
		assertThat(classify(item(ListingStatus.REMOVED, hoursAgo(1), null, null), 5).reasons())
				.containsExactly("Listing was removed or is no longer available.");
	}

	@Test
	void needsAttentionSkipsKeptRemovedListings() {
		WatchedItem removed = item(ListingStatus.REMOVED, hoursAgo(1), null, null);
		assertThat(HealthClassifier.needsAttention(classify(removed, 5))).isTrue();
		assertThat(HealthClassifier.needsAttention(classify(kept(removed), 5))).isFalse();
		assertThat(HealthClassifier.needsAttention(classify(item(ListingStatus.ACTIVE, hoursAgo(1), null, null), 5))).isFalse();
		assertThat(HealthClassifier.needsAttention(classify(item(ListingStatus.ACTIVE, hoursAgo(11), null, null), 5))).isTrue();
	}

	private static ItemHealth classify(WatchedItem item, double intervalHours) {
		return HealthClassifier.classify(item, intervalHours, NOW);
	}

	private static Instant hoursAgo(long hours) {
		return NOW.minus(Duration.ofHours(hours));
	}

	private static WatchedItem item(ListingStatus status, @Nullable Instant lastSuccessAt, @Nullable String lastError,
			@Nullable BigDecimal price) {
		return new WatchedItem("1", Platform.LAZADA, "https://www.lazada.co.th/products/x.html", "X", null, null,
				ItemCategory.OTHER, null, price, null, null, true, status, false, "", NOW, lastSuccessAt, lastError, null,
				false, hoursAgo(48));
	}

	private static WatchedItem kept(WatchedItem i) {
		return new WatchedItem(i.id(), i.platform(), i.url(), i.title(), i.imageUrl(), i.shop(), i.category(), i.variant(),
				i.currentPrice(), i.originalPrice(), i.targetPrice(), i.inStock(), i.listingStatus(), true, i.notes(),
				i.lastCheckedAt(), i.lastSuccessAt(), i.lastError(), i.snoozedUntil(), i.muted(), i.createdAt());
	}
}
