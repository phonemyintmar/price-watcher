package com.pm.price_watcher.alert;

import com.pm.price_watcher.telegram.TelegramBotCondition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

/**
 * Notifier used while the Telegram bot is off (blank/placeholder token or {@code price-watcher.telegram.enabled=false}):
 * writes each message to the log. TelegramNotifier takes over with the opposite condition.
 */
@Component
@Conditional(TelegramBotCondition.Off.class)
public class LoggingNotifier implements Notifier {

	private static final Logger log = LoggerFactory.getLogger(LoggingNotifier.class);

	@Override
	public void send(String text) {
		log.info("Notification (Telegram disabled):\n{}", text);
	}
}
