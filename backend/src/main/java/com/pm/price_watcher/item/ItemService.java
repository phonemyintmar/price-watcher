package com.pm.price_watcher.item;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

/**
 * The watchlist, shared by the REST API and the Telegram bot. Ids are the opaque strings of the API; an id that is
 * not a known item gives a NotFoundException "Item {id} not found.". Validation failures are ApiExceptions with
 * user-facing messages.
 */
public interface ItemService {

	/** Every item, oldest first. */
	List<WatchedItem> list();

	/** Every item with its lowest in-stock price ever seen, oldest first. */
	List<ItemSummary> listWithLowestSeen();

	WatchedItem get(String id);

	/** Resolves short links, detects the platform and visits the page; saves nothing. */
	UrlPreview preview(@Nullable String url);

	/**
	 * Validates and saves a new item with its initial check (first price point) and the default alert rules.
	 * 400: unsupported link, Shein without a valid size, target not positive. 409: same url + variant watched.
	 */
	WatchedItem add(NewItem input);

	WatchedItem update(String id, ItemUpdate update);

	/** Deletes the item with its history, alert rules and compare-group memberships. */
	void delete(String id);

	/** Price points with from <= timestamp <= to (null = open end), oldest first. */
	List<PricePoint> history(String id, @Nullable Instant from, @Nullable Instant to);

	ItemHealth health(String id);

	/** Health of every item, oldest first, OK ones included. */
	List<ItemHealth> healthAll();

	/** Checks the item now and returns its health afterwards (a failed fetch shows up in the health, not as an error). */
	ItemHealth check(String id);

	/** Checks every item now and returns the health of all items afterwards. */
	List<ItemHealth> checkAll();

	/** Keeps a removed listing (stops counting it as needing attention). 409 unless the listing is REMOVED. */
	WatchedItem keep(String id);

	/** Snooze takes 1 to this many whole days. */
	int MAX_SNOOZE_DAYS = 365;

	/**
	 * Silences the item's alerts for {@code days} whole days from now (snoozedUntil = now + days * 24h).
	 * 400 "Snooze for 1 to 365 whole days." when days is missing, fractional or out of range.
	 */
	WatchedItem snooze(String id, @Nullable Double days);

	/** Silences the item's alerts until unmuted. */
	WatchedItem mute(String id);

	/** Clears both the mute and any snooze. */
	WatchedItem unmute(String id);
}
