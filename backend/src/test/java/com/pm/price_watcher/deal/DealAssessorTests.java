package com.pm.price_watcher.deal;

import com.pm.price_watcher.domain.DealVerdict;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.item.PriceLow;
import com.pm.price_watcher.item.PricePoint;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Mirrors the frontend's pricing.test.ts plus the window, day-bucket and threshold edge cases. */
class DealAssessorTests {

	private static final Instant NOW = Instant.parse("2026-12-05T05:00:00Z");

	@Test
	void emptyHistoryIsInsufficient() {
		DealAssessment a = assess(item(100, null), List.of());
		assertThat(a.verdict()).isEqualTo(DealVerdict.INSUFFICIENT_DATA);
		assertThat(a.explanation()).isEqualTo("Only 0 day(s) of price history in the last 30 days; need 7 to judge.");
		assertThat(a.median30d()).isNull();
		assertThat(a.low30d()).isNull();
		assertThat(a.allTimeLow()).isNull();
		assertThat(a.percentVsMedian()).isNull();
		assertThat(a.itemId()).isEqualTo("x");
	}

	@Test
	void needsACurrentPrice() {
		DealAssessment a = assess(item(null, 200), flat(30, 100));
		assertThat(a.verdict()).isEqualTo(DealVerdict.INSUFFICIENT_DATA);
		assertThat(a.explanation()).isEqualTo("No price has been fetched yet.");
		assertThat(a.median30d()).isEqualByComparingTo("100"); // stats are still returned
		assertThat(a.advertisedDiscountPercent()).isNull();
	}

	@Test
	void needsSevenDistinctDays() {
		DealAssessment six = assess(item(100, null), flat(6, 100));
		assertThat(six.verdict()).isEqualTo(DealVerdict.INSUFFICIENT_DATA);
		assertThat(six.explanation()).isEqualTo("Only 6 day(s) of price history in the last 30 days; need 7 to judge.");
		assertThat(six.median30d()).isEqualByComparingTo("100");
		assertThat(six.percentVsMedian()).isEqualByComparingTo("0");
		assertThat(assess(item(100, null), flat(7, 100)).verdict()).isEqualTo(DealVerdict.NORMAL);
	}

	@Test
	void realDeal() {
		DealAssessment a = assess(item(850, null), flat(20, 1000));
		assertThat(a.verdict()).isEqualTo(DealVerdict.REAL_DEAL);
		assertThat(a.median30d()).isEqualByComparingTo("1000");
		assertThat(a.percentVsMedian()).isEqualByComparingTo("-15");
		assertThat(a.explanation()).isEqualTo("฿850 is 15% below the 30-day median of ฿1,000.");
	}

	@Test
	void thresholdsCompareTheRoundedPercent() {
		assertThat(assess(item(900, null), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.REAL_DEAL); // exactly -10
		assertThat(assess(item(900.4, null), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.REAL_DEAL); // -9.96 -> -10.0
		assertThat(assess(item(901, null), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.NORMAL); // -9.9
		assertThat(assess(item(1100, null), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.NORMAL); // exactly +10
		assertThat(assess(item(1100.4, null), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.NORMAL); // 10.04 -> 10.0
		DealAssessment pricier = assess(item(1101, null), flat(20, 1000));
		assertThat(pricier.verdict()).isEqualTo(DealVerdict.PRICIER_THAN_USUAL);
		assertThat(pricier.explanation()).isEqualTo("฿1,101 is 10% above the 30-day median of ฿1,000.");
	}

	@Test
	void fakeDiscount() {
		DealAssessment a = assess(item(1000, 2000), flat(20, 1000));
		assertThat(a.verdict()).isEqualTo(DealVerdict.FAKE_DISCOUNT);
		assertThat(a.advertisedDiscountPercent()).isEqualByComparingTo("50");
		assertThat(a.explanation()).isEqualTo(
				"Claims 50% off ฿2,000, but ฿1,000 is about the same as the usual 30-day median of ฿1,000.");
		assertThat(assess(item(1003, 2000), flat(20, 1000)).explanation()).contains("฿1,003 is about the same as the usual");
		assertThat(assess(item(1040, 2000), flat(20, 1000)).explanation()).contains("฿1,040 is 4% above the usual");
		// a big claim with a price above the pricier threshold is still called fake (fake wins over pricier)
		assertThat(assess(item(1200, 3000), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.FAKE_DISCOUNT);
	}

	@Test
	void fakeDiscountBoundaries() {
		// advertised exactly 30% and price 4.9% below the median: fake
		assertThat(assess(item(951, 1358.57), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.FAKE_DISCOUNT);
		// exactly 5% below the median: not fake (needs > -5)
		assertThat(assess(item(950, 2000), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.NORMAL);
		// advertised 29.9%: not a claim worth checking
		assertThat(assess(item(1000, 1426.6), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.NORMAL);
		// a real deal beats a big claim
		assertThat(assess(item(800, 2000), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.REAL_DEAL);
		// original not above price: no advertised discount
		assertThat(assess(item(1000, 1000), flat(20, 1000)).advertisedDiscountPercent()).isNull();
	}

	@Test
	void normalNearTheMedian() {
		DealAssessment a = assess(item(950, 1100), flat(20, 1000));
		assertThat(a.verdict()).isEqualTo(DealVerdict.NORMAL);
		assertThat(a.advertisedDiscountPercent()).isEqualByComparingTo("13.6");
		assertThat(a.explanation()).isEqualTo("฿950 is close to the 30-day median of ฿1,000.");
		assertThat(assess(item(1050, null), flat(20, 1000)).verdict()).isEqualTo(DealVerdict.NORMAL);
	}

	@Test
	void windowExcludesExactlyThirtyDaysAgoAndTheFuture() {
		List<PricePoint> h = new ArrayList<>(flat(7, 100));
		h.add(at(NOW.minus(Duration.ofDays(30)), 1, true)); // lower bound is exclusive
		h.add(at(NOW.plusMillis(1), 1, true));
		DealAssessment a = assess(item(100, null), h);
		assertLow(a.low30d(), "100", daysAgo(1));
		assertThat(a.allTimeLow().price()).isEqualByComparingTo("1"); // all-time low has no window
		assertThat(a.median30d()).isEqualByComparingTo("100");
	}

	@Test
	void outOfStockPointsNeverCount() {
		List<PricePoint> h = new ArrayList<>(flat(10, 1000));
		h.add(at(daysAgo(0), 10, false));
		DealAssessment a = assess(item(1000, null), h);
		assertThat(a.low30d().price()).isEqualByComparingTo("1000");
		assertThat(a.allTimeLow().price()).isEqualByComparingTo("1000");
		assertThat(a.median30d()).isEqualByComparingTo("1000");
	}

	@Test
	void lowsPickTheMostRecentTie() {
		List<PricePoint> h = List.of(at(daysAgo(60), 500, true), at(daysAgo(50), 300, true), at(daysAgo(40), 100, false),
				at(daysAgo(10), 300, true), at(daysAgo(1), 450, true));
		DealAssessment a = assess(item(450, null), h);
		assertLow(a.allTimeLow(), "300", daysAgo(10));
		assertLow(a.low30d(), "300", daysAgo(10));
	}

	@Test
	void evenCountMedianIsTheMeanOfTheMiddleTwo() {
		DealAssessment a = assess(item(100, null), List.of(at(daysAgo(3), 100, true), at(daysAgo(2), 200, true),
				at(daysAgo(1), 300, true), at(daysAgo(0), 401, true)));
		assertThat(a.median30d()).isEqualByComparingTo("250");
	}

	@Test
	void oneClosingPricePerBangkokDay() {
		// 16:59Z and 17:00Z are 23:59 and 00:00 in Bangkok: two different days
		Instant beforeMidnight = Instant.parse("2026-12-01T16:59:00Z");
		Instant afterMidnight = Instant.parse("2026-12-01T17:00:00Z");
		List<PricePoint> twoDays = List.of(at(beforeMidnight, 100, true), at(afterMidnight, 300, true));
		assertThat(assess(item(100, null), twoDays).explanation()).startsWith("Only 2 day(s)");
		assertThat(assess(item(100, null), twoDays).median30d()).isEqualByComparingTo("200");

		// 17:00Z and 16:59Z next day are the same Bangkok day: the later point is the close
		List<PricePoint> oneDay = List.of(at(afterMidnight, 300, true), at(Instant.parse("2026-12-02T16:59:00Z"), 500, true));
		assertThat(assess(item(100, null), oneDay).explanation()).startsWith("Only 1 day(s)");
		assertThat(assess(item(100, null), oneDay).median30d()).isEqualByComparingTo("500");
	}

	@Test
	void hourlySaleChecksDoNotDominateTheMedian() {
		Instant base = daysAgo(2);
		List<PricePoint> h = new ArrayList<>(List.of(at(daysAgo(4), 1000, true), at(daysAgo(3), 1000, true)));
		IntStream.range(0, 10).forEach(i -> h.add(at(base.plus(Duration.ofHours(i)), i == 9 ? 1000 : 500, true)));
		assertThat(assess(item(1000, null), h).median30d()).isEqualByComparingTo("1000");
	}

	@Test
	void fractionalPricesFormatLikeTheFrontend() {
		DealAssessment a = assess(item(89.5, null), flat(10, 99.5));
		assertThat(a.explanation()).isEqualTo("฿89.5 is 10% below the 30-day median of ฿99.5.");
		assertThat(a.percentVsMedian()).isEqualByComparingTo("-10.1");
	}

	// helpers

	private static void assertLow(@Nullable PriceLow low, String price, Instant timestamp) {
		assertThat(low).isNotNull();
		assertThat(low.price()).isEqualByComparingTo(price);
		assertThat(low.timestamp()).isEqualTo(timestamp);
	}

	private static DealAssessment assess(WatchedItem item, List<PricePoint> history) {
		return DealAssessor.assess(item, history, NOW);
	}

	private static Instant daysAgo(int days) {
		return NOW.minus(Duration.ofDays(days));
	}

	private static PricePoint at(Instant t, double price, boolean inStock) {
		return new PricePoint(t, BigDecimal.valueOf(price), inStock);
	}

	/** One point per day for {@code days} days (oldest first, the last one yesterday) at {@code price}. */
	private static List<PricePoint> flat(int days, double price) {
		return IntStream.range(0, days).mapToObj(i -> at(daysAgo(days - i), price, true)).toList();
	}

	private static WatchedItem item(@Nullable Number price, @Nullable Number original) {
		return new WatchedItem("x", Platform.LAZADA, "https://www.lazada.co.th/products/x.html", "X", null, null,
				ItemCategory.OTHER, null, price == null ? null : new BigDecimal(price.toString()),
				original == null ? null : new BigDecimal(original.toString()), null, true, ListingStatus.ACTIVE, false, "",
				NOW, NOW, null, null, false, NOW);
	}
}
