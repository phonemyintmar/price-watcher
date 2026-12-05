package com.pm.price_watcher.item;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * Input for adding an item (contract type NewItemInput; also the POST /api/items body).
 *
 * @param url         pasted product link (short links allowed)
 * @param variant     Shein size, required for Shein; trimmed, blank = none
 * @param targetPrice optional target in baht, must be positive
 * @param notes       optional free text, default ""
 */
public record NewItem(@Nullable String url, @Nullable String variant, @Nullable BigDecimal targetPrice,
		@Nullable String notes) {
}
