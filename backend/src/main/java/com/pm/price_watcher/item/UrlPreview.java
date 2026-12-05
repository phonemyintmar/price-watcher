package com.pm.price_watcher.item;

import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.List;

/** What a pasted link points to, before it is added (contract type UrlPreview). url is canonical. */
public record UrlPreview(String url, Platform platform, String title, @Nullable String imageUrl, @Nullable String shop,
		ItemCategory category, @Nullable BigDecimal currentPrice, @Nullable BigDecimal originalPrice, boolean inStock,
		List<String> variantOptions, boolean variantRequired) {
}
