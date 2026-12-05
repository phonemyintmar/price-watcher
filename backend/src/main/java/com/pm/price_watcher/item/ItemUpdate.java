package com.pm.price_watcher.item;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * Partial update of an item (contract type ItemUpdate; also the PATCH /api/items/{id} body). A field that is absent
 * stays unchanged; {@code "targetPrice": null} clears the target. Jackson calls a setter for every key present in the
 * JSON, including explicit nulls, which is how "absent" and "null" are told apart.
 */
public class ItemUpdate {

	private @Nullable BigDecimal targetPrice;
	private boolean targetPriceSet;
	private @Nullable String notes;

	public @Nullable BigDecimal getTargetPrice() {
		return targetPrice;
	}

	public void setTargetPrice(@Nullable BigDecimal targetPrice) {
		this.targetPrice = targetPrice;
		this.targetPriceSet = true;
	}

	/** True when the request contained targetPrice (possibly null). */
	public boolean isTargetPriceSet() {
		return targetPriceSet;
	}

	/** New notes; null = unchanged. */
	public @Nullable String getNotes() {
		return notes;
	}

	public void setNotes(@Nullable String notes) {
		this.notes = notes;
	}
}
