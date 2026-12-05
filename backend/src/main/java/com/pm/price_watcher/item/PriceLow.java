package com.pm.price_watcher.item;

import java.math.BigDecimal;
import java.time.Instant;

/** A lowest price and when it was seen (contract type PriceLow). */
public record PriceLow(BigDecimal price, Instant timestamp) {
}
