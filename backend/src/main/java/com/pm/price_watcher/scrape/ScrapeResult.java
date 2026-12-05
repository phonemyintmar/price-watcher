package com.pm.price_watcher.scrape;

import com.pm.price_watcher.domain.ItemCategory;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.List;

/**
 * What one visit of a product page found.
 *
 * @param listingRemoved the page says the product no longer exists (e.g. 404); every other field is then empty
 * @param title          product title (null only when the listing is removed)
 * @param price          current price in baht; null when the page loaded but no price could be read (parser failure)
 * @param originalPrice  advertised "was" price, if any
 * @param inStock        whether the product (or the requested variant) can be bought
 * @param variantOptions sizes offered (Shein); empty for other platforms
 */
public record ScrapeResult(boolean listingRemoved, @Nullable String title, @Nullable String imageUrl, @Nullable String shop,
		ItemCategory category, @Nullable BigDecimal price, @Nullable BigDecimal originalPrice, boolean inStock,
		List<String> variantOptions) {

	/** Result for a listing that no longer exists. */
	public static ScrapeResult removed() {
		return new ScrapeResult(true, null, null, null, ItemCategory.OTHER, null, null, false, List.of());
	}
}
