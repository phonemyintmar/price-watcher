package com.pm.price_watcher.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Alert engine memory for one item, so alerts fire on transitions only. Keyed by the item id. */
@Entity
@Table(name = "item_alert_state")
@Getter
@Setter
@NoArgsConstructor
public class ItemAlertStateEntity {

	@Id
	private Long itemId;

	/** Price was at/below target at the last check; the target alert re-arms once it goes above. */
	private boolean targetConditionActive;

	/** Lowest price already alerted as an all-time low; only a strictly lower price alerts again. */
	private BigDecimal lastAlertedAllTimeLow;

	/** Stock state at the last check (null = unknown); back-in-stock fires on false -> true. */
	private Boolean lastInStock;

	/** Price at the previous check, for PERCENT_DROP / PRICE_INCREASE. */
	private BigDecimal lastObservedPrice;

	/** Checks in a row that found no price. */
	private int consecutiveNoPrice;

	/** Scraper-broken alert already sent for the current no-price streak. */
	private boolean scraperBrokenAlerted;
}
