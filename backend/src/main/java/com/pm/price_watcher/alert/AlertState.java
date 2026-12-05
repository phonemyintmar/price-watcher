package com.pm.price_watcher.alert;

import com.pm.price_watcher.persistence.ItemAlertStateEntity;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * The alert engine's memory of an item (row of item_alert_state), so alerts fire on transitions only.
 *
 * @param targetConditionActive in stock at/below target at the last priced check; the target alert re-arms once false
 * @param lowestSeen            lowest in-stock price seen so far (column last_alerted_all_time_low); null = none yet
 * @param lastInStock           stock at the last priced check; null = unknown
 * @param lastObservedPrice     price at the last priced check (PERCENT_DROP / PRICE_INCREASE baseline)
 * @param consecutiveNoPrice    no-price checks in a row (maintained by the check pipeline, read-only here)
 * @param scraperBrokenAlerted  the scraper-broken alert was sent for the current no-price streak
 */
public record AlertState(boolean targetConditionActive, @Nullable BigDecimal lowestSeen, @Nullable Boolean lastInStock,
		@Nullable BigDecimal lastObservedPrice, int consecutiveNoPrice, boolean scraperBrokenAlerted) {

	/** State of an item that was never checked. */
	public static final AlertState INITIAL = new AlertState(false, null, null, null, 0, false);

	static AlertState from(ItemAlertStateEntity e) {
		return new AlertState(e.isTargetConditionActive(), e.getLastAlertedAllTimeLow(), e.getLastInStock(),
				e.getLastObservedPrice(), e.getConsecutiveNoPrice(), e.isScraperBrokenAlerted());
	}

	/** Copies the engine-owned columns onto the entity (the no-price streak belongs to the check pipeline). */
	void applyTo(ItemAlertStateEntity e) {
		e.setTargetConditionActive(targetConditionActive);
		e.setLastAlertedAllTimeLow(lowestSeen);
		e.setLastInStock(lastInStock);
		e.setLastObservedPrice(lastObservedPrice);
		e.setScraperBrokenAlerted(scraperBrokenAlerted);
	}
}
