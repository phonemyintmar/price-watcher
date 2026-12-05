package com.pm.price_watcher.item;

import org.jspecify.annotations.Nullable;

/** An item with its lowest in-stock price ever seen (null when it never had one); for list views such as Telegram /list. */
public record ItemSummary(WatchedItem item, @Nullable PriceLow lowestSeen) {
}
