package com.pm.price_watcher.alert;

import com.pm.price_watcher.alert.Alert.Type;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.item.ItemCheckedEvent.Observation;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Decides which alerts a check raises (pure; no I/O). Alerts fire on transitions only, using {@link AlertState}
 * rather than the raw previous observation (which may be a no-price row):
 * <ul>
 * <li>AT_OR_BELOW_TARGET: in stock at/below the target now, but not at the last priced check; re-arms once the price
 * is above target (or sold out). The first check can fire it.</li>
 * <li>ALL_TIME_LOW: in stock and strictly below the lowest in-stock price seen before; the first one never fires.</li>
 * <li>BACK_IN_STOCK: the last priced check was sold out, this one is in stock.</li>
 * <li>PERCENT_DROP (each rule): in stock and price &lt;= last priced check's price x (1 - percent/100).</li>
 * <li>PRICE_INCREASE: in stock and price &gt; last priced check's price.</li>
 * <li>SCRAPER_BROKEN (built in, always on): once when the item turns PARSER_BROKEN; re-arms when the no-price streak
 * resets (price found or listing removed). Not silenced: it is an operator alert.</li>
 * </ul>
 * Price alerts need a price; a sold-out price still updates the state but never fires one. No-price checks and checks
 * that recorded nothing leave the price state alone. A muted/snoozed item gets no rule alerts, but its state still
 * advances, so unmuting never replays old alerts. Disabled rules never fire.
 */
public final class AlertEvaluator {

	private AlertEvaluator() {
	}

	/** The alerts to send (no duplicates, rule order) and the state to store. */
	public record Evaluation(List<Alert> alerts, AlertState state) {
	}

	/**
	 * @param item     the item after the check (target, listing status)
	 * @param rules    the item's rules (disabled ones are ignored)
	 * @param state    state before this check, with the pipeline's updated no-price streak
	 * @param current  what this check recorded (null: listing removed / page not fetched)
	 * @param silenced item muted or snoozed now
	 */
	public static Evaluation evaluate(WatchedItem item, List<AlertRule> rules, AlertState state,
			@Nullable Observation current, boolean silenced) {
		Set<Alert> alerts = new LinkedHashSet<>();
		AlertState next = state;

		if (current != null && current.price() != null) {
			BigDecimal price = current.price();
			boolean inStock = current.inStock();
			BigDecimal previous = state.lastObservedPrice();
			BigDecimal lowest = state.lowestSeen();
			boolean atTarget = inStock && item.targetPrice() != null && price.compareTo(item.targetPrice()) <= 0;
			if (!silenced) {
				for (AlertRule rule : rules) {
					if (!rule.enabled()) {
						continue;
					}
					boolean fires = switch (rule.kind()) {
						case AT_OR_BELOW_TARGET -> atTarget && !state.targetConditionActive();
						case ALL_TIME_LOW -> inStock && lowest != null && price.compareTo(lowest) < 0;
						case BACK_IN_STOCK -> inStock && Boolean.FALSE.equals(state.lastInStock());
						case PERCENT_DROP -> inStock && previous != null && rule.percent() != null
								&& isDropOf(previous, price, rule.percent());
						case PRICE_INCREASE -> inStock && previous != null && price.compareTo(previous) > 0;
					};
					if (fires) {
						alerts.add(new Alert(Type.valueOf(rule.kind().name()), rule.percent()));
					}
				}
			}
			BigDecimal newLowest = inStock && (lowest == null || price.compareTo(lowest) < 0) ? price : lowest;
			next = new AlertState(atTarget, newLowest, inStock, price, state.consecutiveNoPrice(),
					state.scraperBrokenAlerted());
		}

		boolean brokenAlerted = next.consecutiveNoPrice() > 0 && next.scraperBrokenAlerted();
		if (item.listingStatus() == ListingStatus.PARSER_BROKEN && !brokenAlerted) {
			alerts.add(Alert.of(Type.SCRAPER_BROKEN));
			brokenAlerted = true;
		}
		next = new AlertState(next.targetConditionActive(), next.lowestSeen(), next.lastInStock(),
				next.lastObservedPrice(), next.consecutiveNoPrice(), brokenAlerted);
		return new Evaluation(List.copyOf(alerts), next);
	}

	/** price <= previous x (1 - percent/100), exact (no rounding). */
	private static boolean isDropOf(BigDecimal previous, BigDecimal price, double percent) {
		BigDecimal threshold = previous.multiply(BigDecimal.valueOf(100 - percent));
		return price.multiply(BigDecimal.valueOf(100)).compareTo(threshold) <= 0;
	}
}
