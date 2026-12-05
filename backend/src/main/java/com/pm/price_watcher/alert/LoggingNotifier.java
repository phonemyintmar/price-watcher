package com.pm.price_watcher.alert;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/**
 * Notifier used while the Telegram bot is disabled (blank {@code price-watcher.telegram.token}): writes each message
 * to the log. A Telegram notifier takes over with the opposite condition.
 */
@Component
@ConditionalOnExpression("'${price-watcher.telegram.token:}'.isBlank()")
public class LoggingNotifier implements Notifier {

	private static final Logger log = LoggerFactory.getLogger(LoggingNotifier.class);

	@Override
	public void send(String text) {
		log.info("Notification (Telegram disabled):\n{}", text);
	}
}
