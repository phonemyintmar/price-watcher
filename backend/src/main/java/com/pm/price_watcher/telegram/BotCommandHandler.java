package com.pm.price_watcher.telegram;

/**
 * Turns one chat message from an allowed chat into the bot's reply. All commands work on the shared watchlist (the
 * same items and ids as the web app), so the chat id is not needed. Transport-free: the poller passes text in and
 * sends the reply back.
 */
public interface BotCommandHandler {

	/** @return the reply text; never blank (errors and unknown commands get a usage/error message) */
	String handle(String text);
}
