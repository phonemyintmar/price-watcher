package com.pm.price_watcher.alert;

import com.pm.price_watcher.alert.Alert.Type;
import com.pm.price_watcher.domain.HealthStatus;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.item.ItemHealth;
import com.pm.price_watcher.item.ItemSummary;
import com.pm.price_watcher.item.PriceLow;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Alert message and daily summary texts. */
class AlertTextTests {

	private static final Instant NOW = Instant.parse("2026-12-05T05:00:00Z");
	private static final LocalDate DAY = LocalDate.of(2026, 12, 5);

	@Test
	void alertMessageListsEveryAlertWithItemPricesTargetAndUrl() {
		WatchedItem item = item("12", Platform.LAZADA, null, "5490", "5500", true, ListingStatus.ACTIVE, false);
		String text = AlertMessages.format(item, List.of(Alert.of(Type.AT_OR_BELOW_TARGET), Alert.of(Type.ALL_TIME_LOW),
				new Alert(Type.PERCENT_DROP, 12.5), Alert.of(Type.BACK_IN_STOCK), Alert.of(Type.PRICE_INCREASE)),
				new BigDecimal("5990"), new BigDecimal("5490"));
		assertThat(text).isEqualTo("""
				Target price reached; New all-time low; Price dropped 12.5% or more; Back in stock; Price went up
				#12 Item 12 (Lazada)
				Price: ฿5,990 → ฿5,490 (target ฿5,500)
				https://example.test/12""");
	}

	@Test
	void alertMessageWithoutOldPriceTargetOrNewPrice() {
		WatchedItem shein = item("3", Platform.SHEIN, "M", "390.5", null, true, ListingStatus.ACTIVE, false);
		assertThat(AlertMessages.format(shein, List.of(new Alert(Type.PERCENT_DROP, 10.0)), null, new BigDecimal("390.5")))
				.isEqualTo("Price dropped 10% or more\n#3 Item 3 [M] (Shein)\nPrice: ฿390.5 (no target)\nhttps://example.test/3");
		WatchedItem broken = item("4", Platform.SHOPEE, null, "100", "90", true, ListingStatus.PARSER_BROKEN, false);
		assertThat(AlertMessages.format(broken, List.of(Alert.of(Type.SCRAPER_BROKEN)), new BigDecimal("100"), null))
				.isEqualTo("""
						Can't read the price: no price found in 2 checks in a row
						#4 Item 4 (Shopee)
						Last known price: ฿100 (target ฿90)
						https://example.test/4""");
	}

	@Test
	void dailySummaryShowsCurrentLowestTargetAndAttentionFlags() {
		WatchedItem ok = item("1", Platform.LAZADA, null, "5490", "5000", true, ListingStatus.ACTIVE, false);
		WatchedItem broken = item("2", Platform.SHEIN, "M", "390", null, false, ListingStatus.PARSER_BROKEN, false);
		WatchedItem removed = item("3", Platform.SHOPEE, null, null, null, true, ListingStatus.REMOVED, false);
		WatchedItem kept = item("4", Platform.SHOPEE, null, "10", null, true, ListingStatus.REMOVED, true);
		WatchedItem stale = item("5", Platform.LAZADA, null, "20", "25", true, ListingStatus.ACTIVE, false);
		String text = DailySummary.format(DAY,
				List.of(summary(ok, "5290"), summary(broken, "350"), summary(removed, null), summary(kept, "10"),
						summary(stale, "20")),
				List.of(health(ok, HealthStatus.OK), health(broken, HealthStatus.PARSER_BROKEN),
						health(removed, HealthStatus.DEAD_LISTING), health(kept, HealthStatus.DEAD_LISTING),
						health(stale, HealthStatus.STALE)));
		assertThat(text).isEqualTo("""
				Daily summary, Sat 5 Dec 2026
				5 items watched, 3 need attention.

				#1 Item 1 (Lazada)
				now ฿5,490 · lowest ฿5,290 · target ฿5,000

				#2 Item 2 [M] (Shein)
				now ฿390 (sold out) · lowest ฿350 · no target
				Needs attention: Can't read page

				#3 Item 3 (Shopee)
				now unknown · lowest unknown · no target
				Needs attention: Listing removed

				#4 Item 4 (Shopee)
				now ฿10 · lowest ฿10 · no target

				#5 Item 5 (Lazada)
				now ฿20 · lowest ฿20 · target ฿25
				Needs attention: Stale""");
	}

	@Test
	void dailySummaryOfOneOrNoItems() {
		assertThat(DailySummary.format(DAY, List.of(), List.of())).isEqualTo("Daily summary, Sat 5 Dec 2026\nNo items watched.");
		WatchedItem ok = item("1", Platform.LAZADA, null, "1", null, true, ListingStatus.ACTIVE, false);
		assertThat(DailySummary.format(DAY, List.of(summary(ok, "1")), List.of(health(ok, HealthStatus.OK))))
				.startsWith("Daily summary, Sat 5 Dec 2026\n1 item watched, 0 need attention.\n\n#1 Item 1 (Lazada)");
	}

	private static ItemSummary summary(WatchedItem item, @Nullable String low) {
		return new ItemSummary(item, low == null ? null : new PriceLow(new BigDecimal(low), NOW));
	}

	private static ItemHealth health(WatchedItem item, HealthStatus status) {
		return new ItemHealth(item, status, List.of());
	}

	private static WatchedItem item(String id, Platform platform, @Nullable String variant, @Nullable String price,
			@Nullable String target, boolean inStock, ListingStatus status, boolean removalDismissed) {
		return new WatchedItem(id, platform, "https://example.test/" + id, "Item " + id, null, null, ItemCategory.OTHER,
				variant, price == null ? null : new BigDecimal(price), null, target == null ? null : new BigDecimal(target),
				inStock, status, removalDismissed, "", null, null, null, null, false, NOW);
	}
}
