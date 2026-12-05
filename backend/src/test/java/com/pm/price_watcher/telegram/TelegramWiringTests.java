package com.pm.price_watcher.telegram;

import com.pm.price_watcher.alert.LoggingNotifier;
import com.pm.price_watcher.alert.Notifier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/** With a real-looking token the bot beans replace the logging notifier and polling starts (Telegram client mocked). */
@SpringBootTest(properties = {"price-watcher.telegram.enabled=true",
		"price-watcher.telegram.token=123456789:AAHdqTcvCH1vGWJxfSeofSAsTESTTESTTEST",
		"price-watcher.telegram.allowed-chat-ids=11,22"})
@ActiveProfiles("local")
@DirtiesContext // stops the poller thread instead of leaving it running in the cached context
class TelegramWiringTests {

	@Autowired ApplicationContext context;
	@Autowired Notifier notifier;
	@MockitoBean TelegramClient telegram;

	@Test
	void botBeansAreWiredAndPolling() {
		given(telegram.getUpdates(anyLong(), any())).willAnswer(call -> {
			Thread.sleep(50); // stands in for the long poll
			return List.of();
		});

		assertThat(notifier).isInstanceOf(TelegramNotifier.class);
		assertThat(context.getBeanNamesForType(LoggingNotifier.class)).isEmpty();
		assertThat(context.getBean(TelegramPollerImpl.class).isRunning()).isTrue();
		verify(telegram, timeout(2000).atLeastOnce()).getUpdates(anyLong(), any(Duration.class));

		notifier.send("hello");
		verify(telegram).sendMessage(11, "hello");
		verify(telegram).sendMessage(22, "hello");
	}
}
