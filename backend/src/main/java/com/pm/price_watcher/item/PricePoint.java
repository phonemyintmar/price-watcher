package com.pm.price_watcher.item;

import com.pm.price_watcher.persistence.PriceObservationEntity;

import java.math.BigDecimal;
import java.time.Instant;

/** One history point (contract type PricePoint). Only observations with a price become points. */
public record PricePoint(Instant timestamp, BigDecimal price, boolean inStock) {

	public static PricePoint from(PriceObservationEntity o) {
		return new PricePoint(o.getObservedAt(), o.getPrice(), o.isInStock());
	}
}
