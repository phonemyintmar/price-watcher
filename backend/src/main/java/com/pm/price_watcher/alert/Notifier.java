package com.pm.price_watcher.alert;

/**
 * Delivers alert and summary texts to everyone who should get them (Telegram: every allow-listed chat). Callers treat
 * a failure as non-fatal: they log it and carry on.
 */
public interface Notifier {

	/** Sends one plain-text message to all recipients. */
	void send(String text);
}
