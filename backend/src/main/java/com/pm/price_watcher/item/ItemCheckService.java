package com.pm.price_watcher.item;

import com.pm.price_watcher.persistence.WatchedItemEntity;
import com.pm.price_watcher.scrape.ScrapeResult;

import java.time.Instant;

/**
 * The check pipeline: visit an item's page and record what was found. Every check publishes an
 * {@link ItemCheckedEvent}. The scheduler and "check now" call {@link #check(long)}.
 */
public interface ItemCheckService {

	/** Lowest number of no-price checks in a row that marks a listing PARSER_BROKEN. */
	int PARSER_BROKEN_AFTER_NO_PRICE_CHECKS = 2;
	String LISTING_NOT_FOUND = "Listing not found (404).";
	String PRICE_NOT_FOUND = "Price element not found on page.";

	/**
	 * Scrapes the item's page and records the result (one transaction per item). A page that cannot be fetched is
	 * recorded as lastError, not thrown.
	 *
	 * @throws com.pm.price_watcher.web.NotFoundException if the item does not exist
	 */
	WatchedItem check(long itemId);

	/**
	 * Records an already scraped result for a saved item (used by add for its initial check, so the page is visited
	 * once). Must run inside the caller's transaction.
	 */
	WatchedItem record(WatchedItemEntity item, ScrapeResult result, Instant now);
}
