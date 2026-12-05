package com.pm.price_watcher.deal;

import com.pm.price_watcher.domain.DealVerdict;
import com.pm.price_watcher.item.PriceLow;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * Deal verdict of one item (contract type DealAssessment). Percents are signed and rounded to 1 decimal;
 * percentVsMedian is negative when the price is below the 30-day median.
 */
public record DealAssessment(String itemId, DealVerdict verdict, @Nullable BigDecimal currentPrice,
		@Nullable BigDecimal median30d, @Nullable PriceLow low30d, @Nullable PriceLow allTimeLow,
		@Nullable BigDecimal percentVsMedian, @Nullable BigDecimal advertisedDiscountPercent, String explanation) {
}
