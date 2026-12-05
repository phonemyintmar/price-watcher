package com.pm.price_watcher.telegram;

import com.pm.price_watcher.config.PriceWatcherProperties;
import com.pm.price_watcher.persistence.TelegramStateEntity;
import com.pm.price_watcher.persistence.TelegramStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * getUpdates long-poll loop on the "telegram-poller" thread, started/stopped with the application context. The offset
 * (telegram_state.last_update_id) is saved before each message is handled: a crash never replays a command, at the cost
 * of possibly losing its reply. Messages from chats outside the allow-list get no reply; their chat id is logged.
 */
@Component
@Conditional(TelegramBotCondition.class)
public class TelegramPollerImpl implements TelegramPoller, SmartLifecycle {

	private static final Logger log = LoggerFactory.getLogger(TelegramPollerImpl.class);

	/** How long one getUpdates waits for messages. */
	static final Duration POLL_TIMEOUT = Duration.ofSeconds(30);
	private static final Duration MAX_BACKOFF = Duration.ofMinutes(5);
	static final String FAILED_REPLY = "Something went wrong. Please try again later.";

	private final TelegramClient client;
	private final BotCommandHandler handler;
	private final TelegramStateRepository state;
	private final List<Long> allowedChats;
	private final Duration firstBackoff;
	private volatile boolean running;
	private Thread thread;

	@Autowired
	public TelegramPollerImpl(TelegramClient client, BotCommandHandler handler, TelegramStateRepository state,
			PriceWatcherProperties properties) {
		this(client, handler, state, properties.telegram().allowedChatIds(), Duration.ofSeconds(1));
	}

	/** Tests pass a fake client and a short backoff. */
	TelegramPollerImpl(TelegramClient client, BotCommandHandler handler, TelegramStateRepository state,
			List<Long> allowedChats, Duration firstBackoff) {
		this.client = client;
		this.handler = handler;
		this.state = state;
		this.allowedChats = List.copyOf(allowedChats);
		this.firstBackoff = firstBackoff;
	}

	@Override
	public void pollOnce() {
		long lastHandled = loadState().getLastUpdateId();
		for (TelegramClient.Update update : client.getUpdates(lastHandled + 1, POLL_TIMEOUT)) {
			if (update.updateId() <= lastHandled) {
				continue; // already handled (Telegram resent it)
			}
			saveOffset(update.updateId());
			lastHandled = update.updateId();
			handle(update);
		}
	}

	/** Answers one message; failures are logged so the next update still gets handled. */
	private void handle(TelegramClient.Update update) {
		if (update.chatId() == null || update.text() == null) {
			return; // not a text message
		}
		long chatId = update.chatId();
		if (!allowedChats.contains(chatId)) {
			log.info("Ignoring a message from chat {}: not in price-watcher.telegram.allowed-chat-ids", chatId);
			return;
		}
		String reply;
		try {
			reply = handler.handle(update.text());
		} catch (RuntimeException e) {
			log.error("Telegram command failed", e);
			reply = FAILED_REPLY;
		}
		try {
			client.sendMessage(chatId, reply);
		} catch (RuntimeException e) {
			log.warn("Could not reply to chat {}: {}", chatId, e.getMessage());
		}
	}

	private TelegramStateEntity loadState() {
		return state.findById(TelegramStateEntity.SINGLETON_ID).orElseThrow(); // seeded by schema.sql
	}

	private void saveOffset(long updateId) {
		TelegramStateEntity entity = loadState();
		entity.setLastUpdateId(updateId);
		state.save(entity);
	}

	/** Polls until stopped; failures back off 1s, 2s, 4s, ... up to 5 min, reset by the next good poll. */
	private void run() {
		Duration backoff = firstBackoff;
		while (running) {
			try {
				pollOnce();
				backoff = firstBackoff;
			} catch (RuntimeException e) {
				if (!running) {
					break; // interrupted by stop()
				}
				log.warn("Telegram polling failed, retrying in {}s: {}", backoff.toSeconds(), e.getMessage());
				try {
					Thread.sleep(backoff);
				} catch (InterruptedException interrupted) {
					break;
				}
				backoff = backoff.multipliedBy(2).compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : backoff.multipliedBy(2);
			}
		}
	}

	@Override
	public synchronized void start() {
		if (allowedChats.isEmpty()) {
			log.warn("Telegram bot is on but price-watcher.telegram.allowed-chat-ids is empty: every message is ignored");
		}
		running = true;
		thread = Thread.ofPlatform().name("telegram-poller").daemon().start(this::run);
		log.info("Telegram bot polling started for {} allowed chat(s)", allowedChats.size());
	}

	@Override
	public synchronized void stop() {
		running = false;
		if (thread != null) {
			thread.interrupt(); // aborts the long poll
			try {
				thread.join(Duration.ofSeconds(5));
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			thread = null;
		}
	}

	@Override
	public boolean isRunning() {
		return running;
	}
}
