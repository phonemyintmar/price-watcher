package com.pm.price_watcher.telegram;

/**
 * Long-polls Telegram for messages and answers allowed chats via {@link BotCommandHandler}. Runs on its own background
 * thread while the bot is enabled.
 */
public interface TelegramPoller {

	/**
	 * One getUpdates round: waits for new messages, answers each one from an allowed chat, ignores the rest, and stores
	 * the update offset (so a restart doesn't replay them).
	 *
	 * @throws TelegramException when getUpdates fails (the loop backs off and retries)
	 */
	void pollOnce();
}
