package com.pm.price_watcher.telegram;

import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.List;

/** Transport to the Telegram Bot API. No command logic here; failures are {@link TelegramException}s. */
public interface TelegramClient {

	/**
	 * Long-polls for new messages (getUpdates): waits up to {@code timeout} for updates with id >= {@code offset}.
	 * Asking with an offset confirms (drops on Telegram's side) every earlier update.
	 */
	List<Update> getUpdates(long offset, Duration timeout);

	/** Sends a plain-text message (split into several when longer than Telegram's limit). */
	void sendMessage(long chatId, String text);

	/**
	 * One incoming update, reduced to what the bot uses.
	 *
	 * @param chatId null when the update is not a message (e.g. an edited message)
	 * @param text   null for non-text messages (stickers, photos, ...)
	 */
	record Update(long updateId, @Nullable Long chatId, @Nullable String text) {
	}
}
