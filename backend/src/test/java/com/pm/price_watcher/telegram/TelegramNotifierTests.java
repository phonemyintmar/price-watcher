package com.pm.price_watcher.telegram;

import com.pm.price_watcher.config.PriceWatcherProperties;
import com.pm.price_watcher.telegram.FakeTelegramClient.Sent;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TelegramNotifierTests {

	FakeTelegramClient telegram = new FakeTelegramClient();

	@Test
	void sendsToEveryAllowedChatEvenWhenOneFails() {
		telegram.failingChats.add(2L);

		notifier(List.of(1L, 2L, 3L)).send("Target price reached");

		assertThat(telegram.sent).containsExactly(new Sent(1, "Target price reached"), new Sent(3, "Target price reached"));
	}

	@Test
	void noAllowedChatsSendsNothing() {
		notifier(List.of()).send("hi");

		assertThat(telegram.sent).isEmpty();
	}

	private TelegramNotifier notifier(List<Long> chats) {
		return new TelegramNotifier(telegram, new PriceWatcherProperties(ZoneId.of("Asia/Bangkok"),
				new PriceWatcherProperties.Cors(List.of()), new PriceWatcherProperties.Telegram("1:x", chats, LocalTime.NOON)));
	}
}
