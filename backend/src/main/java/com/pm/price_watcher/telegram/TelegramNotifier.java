package com.pm.price_watcher.telegram;

import com.pm.price_watcher.alert.Notifier;
import com.pm.price_watcher.config.PriceWatcherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import java.util.List;

/** Sends alerts and the daily summary to every allow-listed chat; one failing chat doesn't stop the others. */
@Component
@Conditional(TelegramBotCondition.class)
public class TelegramNotifier implements Notifier {

	private static final Logger log = LoggerFactory.getLogger(TelegramNotifier.class);

	private final TelegramClient client;
	private final List<Long> chats;

	public TelegramNotifier(TelegramClient client, PriceWatcherProperties properties) {
		this.client = client;
		this.chats = List.copyOf(properties.telegram().allowedChatIds());
	}

	@Override
	public void send(String text) {
		if (chats.isEmpty()) {
			log.warn("No allowed Telegram chats, notification dropped:\n{}", text);
		}
		for (long chat : chats) {
			try {
				client.sendMessage(chat, text);
			} catch (RuntimeException e) {
				log.warn("Could not send a notification to chat {}: {}", chat, e.getMessage());
			}
		}
	}
}
