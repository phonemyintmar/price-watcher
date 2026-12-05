package com.pm.price_watcher.telegram;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory Telegram: queued getUpdates answers (a RuntimeException entry is thrown), recorded sends. No network. */
class FakeTelegramClient implements TelegramClient {

	record Sent(long chatId, String text) {
	}

	final Deque<Object> polls = new ArrayDeque<>();
	final List<Long> offsets = Collections.synchronizedList(new ArrayList<>());
	final List<Sent> sent = Collections.synchronizedList(new ArrayList<>());
	final Set<Long> failingChats = ConcurrentHashMap.newKeySet();

	@Override
	public synchronized List<Update> getUpdates(long offset, Duration timeout) {
		offsets.add(offset);
		Object next = polls.poll();
		if (next instanceof RuntimeException e) {
			throw e;
		}
		@SuppressWarnings("unchecked")
		List<Update> updates = next == null ? List.of() : (List<Update>) next;
		return updates;
	}

	@Override
	public void sendMessage(long chatId, String text) {
		if (failingChats.contains(chatId)) {
			throw new TelegramException("sendMessage failed: HTTP 403 bot was blocked by the user");
		}
		sent.add(new Sent(chatId, text));
	}
}
