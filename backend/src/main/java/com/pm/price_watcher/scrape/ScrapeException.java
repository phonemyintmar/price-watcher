package com.pm.price_watcher.scrape;

/**
 * The page could not be fetched at all (timeout, network error, blocked, login wall). The message is stored as the
 * item's {@code lastError} and shown to the user, so keep it short and readable.
 */
public class ScrapeException extends RuntimeException {

	public ScrapeException(String message, Throwable cause) {
		super(message, cause);
	}
}
