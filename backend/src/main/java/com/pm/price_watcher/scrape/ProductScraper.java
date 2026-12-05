package com.pm.price_watcher.scrape;

import com.pm.price_watcher.domain.Platform;
import org.jspecify.annotations.Nullable;

/**
 * Reads a product page. The only implementation today is {@link MockProductScraper}; the real one (Playwright with
 * the logged-in platform sessions and one parser per site) replaces it behind this interface.
 */
public interface ProductScraper {

	/**
	 * Visits a product page.
	 *
	 * @param platform platform the url belongs to (picks the parser)
	 * @param url      canonical product url (short links already resolved)
	 * @param variant  Shein size to read price/stock for; null for other platforms or a preview
	 * @throws ScrapeException when the page could not be loaded at all
	 */
	ScrapeResult scrape(Platform platform, String url, @Nullable String variant);
}
