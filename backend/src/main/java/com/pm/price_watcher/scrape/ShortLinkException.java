package com.pm.price_watcher.scrape;

/** A short link could not be resolved (network error, timeout, too many redirects, bad Location). */
public class ShortLinkException extends RuntimeException {

	public ShortLinkException(String message) {
		super(message);
	}

	public ShortLinkException(String message, Throwable cause) {
		super(message, cause);
	}
}
