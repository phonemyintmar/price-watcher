package com.pm.price_watcher.deal;

import com.pm.price_watcher.domain.DealVerdict;
import com.pm.price_watcher.domain.Money;
import com.pm.price_watcher.item.PriceLow;
import com.pm.price_watcher.item.PricePoint;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Port of the frontend's {@code assessDeal} (frontend/src/domain/pricing.ts): today's price vs the median of
 * daily closing prices over the last 30 days, plus a check of the advertised discount. Arithmetic is done in
 * doubles with JavaScript's rounding so verdicts, percents and texts match the frontend exactly.
 */
public final class DealAssessor {

	public static final int RECENT_WINDOW_DAYS = 30;
	public static final int MIN_DAYS_FOR_VERDICT = 7;
	static final double REAL_DEAL_BELOW_MEDIAN_PERCENT = 10;
	static final double PRICIER_ABOVE_MEDIAN_PERCENT = 10;
	static final double FAKE_DISCOUNT_MIN_ADVERTISED_PERCENT = 30;
	static final double FAKE_DISCOUNT_MAX_BELOW_MEDIAN_PERCENT = 5;

	private static final long DAY_MS = Duration.ofDays(1).toMillis();
	// Thailand is UTC+7 with no DST, so daily buckets follow the shopper's calendar day.
	private static final long BANGKOK_OFFSET_MS = Duration.ofHours(7).toMillis();

	private DealAssessor() {
	}

	/**
	 * @param history the item's price points (with a price), oldest first
	 * @param now     end of the 30-day window (inclusive)
	 */
	public static DealAssessment assess(WatchedItem item, List<PricePoint> history, Instant now) {
		BigDecimal price = item.currentPrice();
		BigDecimal originalPrice = item.originalPrice();
		List<PricePoint> recent = inStockWithin(history, now);
		double[] closes = dailyCloses(recent);
		Double median = median(closes);
		Double percentVsMedian = price != null && median != null && median != 0
				? round1((price.doubleValue() - median) / median * 100) : null;
		Double advertised = price != null && originalPrice != null && originalPrice.compareTo(price) > 0
				? round1((originalPrice.doubleValue() - price.doubleValue()) / originalPrice.doubleValue() * 100) : null;

		DealVerdict verdict;
		String explanation;
		if (price == null) {
			verdict = DealVerdict.INSUFFICIENT_DATA;
			explanation = "No price has been fetched yet.";
		} else if (median == null || percentVsMedian == null || closes.length < MIN_DAYS_FOR_VERDICT) {
			verdict = DealVerdict.INSUFFICIENT_DATA;
			explanation = "Only " + closes.length + " day(s) of price history in the last " + RECENT_WINDOW_DAYS
					+ " days; need " + MIN_DAYS_FOR_VERDICT + " to judge.";
		} else {
			String priceText = Money.formatThb(price);
			String medianText = Money.formatThb(BigDecimal.valueOf(median));
			long diff = Math.abs(Math.round(percentVsMedian));
			if (percentVsMedian <= -REAL_DEAL_BELOW_MEDIAN_PERCENT) {
				verdict = DealVerdict.REAL_DEAL;
				explanation = priceText + " is " + diff + "% below the 30-day median of " + medianText + ".";
			} else if (advertised != null && advertised >= FAKE_DISCOUNT_MIN_ADVERTISED_PERCENT
					&& percentVsMedian > -FAKE_DISCOUNT_MAX_BELOW_MEDIAN_PERCENT) {
				// Within half a percent rounds to "0% above", so call it the same price instead.
				String vs = percentVsMedian > 0 && diff > 0 ? diff + "% above" : "about the same as";
				verdict = DealVerdict.FAKE_DISCOUNT;
				explanation = "Claims " + Math.round(advertised) + "% off " + Money.formatThb(originalPrice) + ", but "
						+ priceText + " is " + vs + " the usual 30-day median of " + medianText + ".";
			} else if (percentVsMedian > PRICIER_ABOVE_MEDIAN_PERCENT) {
				verdict = DealVerdict.PRICIER_THAN_USUAL;
				explanation = priceText + " is " + diff + "% above the 30-day median of " + medianText + ".";
			} else {
				verdict = DealVerdict.NORMAL;
				explanation = priceText + " is close to the 30-day median of " + medianText + ".";
			}
		}
		return new DealAssessment(item.id(), verdict, price, decimal(median), lowest(recent), lowest(history),
				decimal(percentVsMedian), decimal(advertised), explanation);
	}

	/** Lowest in-stock price; on ties the most recent time it was seen (null when there is none). */
	public static @Nullable PriceLow lowest(List<PricePoint> history) {
		PriceLow low = null;
		for (PricePoint p : history) {
			if (!p.inStock()) {
				continue;
			}
			int cmp = low == null ? -1 : p.price().compareTo(low.price());
			if (cmp < 0 || (cmp == 0 && p.timestamp().isAfter(low.timestamp()))) {
				low = new PriceLow(p.price(), p.timestamp());
			}
		}
		return low;
	}

	// Out-of-stock prices are not buyable, so they never count towards lows or medians. Window: now-30d < t <= now.
	private static List<PricePoint> inStockWithin(List<PricePoint> history, Instant now) {
		long to = now.toEpochMilli();
		long from = to - RECENT_WINDOW_DAYS * DAY_MS;
		return history.stream().filter(p -> {
			long t = p.timestamp().toEpochMilli();
			return p.inStock() && t > from && t <= to;
		}).toList();
	}

	// Last price of each Bangkok calendar day, so hourly sale-mode checks don't outweigh normal days.
	private static double[] dailyCloses(List<PricePoint> points) {
		Map<Long, PricePoint> byDay = new LinkedHashMap<>();
		for (PricePoint p : points) {
			long t = p.timestamp().toEpochMilli();
			long day = Math.floorDiv(t + BANGKOK_OFFSET_MS, DAY_MS);
			PricePoint seen = byDay.get(day);
			if (seen == null || t >= seen.timestamp().toEpochMilli()) {
				byDay.put(day, p);
			}
		}
		return byDay.values().stream().mapToDouble(p -> p.price().doubleValue()).toArray();
	}

	private static @Nullable Double median(double[] values) {
		if (values.length == 0) {
			return null;
		}
		double[] sorted = values.clone();
		Arrays.sort(sorted);
		int mid = sorted.length / 2;
		return sorted.length % 2 == 1 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
	}

	/** JavaScript's Math.round(n * 10) / 10 (Java's Math.round also rounds half up). */
	private static double round1(double n) {
		return Math.round(n * 10) / 10.0;
	}

	private static @Nullable BigDecimal decimal(@Nullable Double value) {
		return value == null ? null : BigDecimal.valueOf(value);
	}
}
