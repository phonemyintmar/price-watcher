package com.pm.price_watcher.telegram;

/** A Bot API call failed. Messages never contain the bot token. */
public class TelegramException extends RuntimeException {

	public TelegramException(String message) {
		super(message);
	}
}
