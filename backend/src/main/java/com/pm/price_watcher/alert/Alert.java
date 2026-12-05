package com.pm.price_watcher.alert;

import org.jspecify.annotations.Nullable;

/**
 * One alert raised by a check.
 *
 * @param type    which rule (or the built-in scraper-broken alert) fired
 * @param percent the rule's percent for PERCENT_DROP, else null
 */
public record Alert(Type type, @Nullable Double percent) {

	/** The five rule kinds plus the built-in, always-on scraper-broken alert. */
	public enum Type {
		AT_OR_BELOW_TARGET, PERCENT_DROP, ALL_TIME_LOW, BACK_IN_STOCK, PRICE_INCREASE, SCRAPER_BROKEN
	}

	static Alert of(Type type) {
		return new Alert(type, null);
	}
}
