package com.pm.price_watcher.telegram;

import com.pm.price_watcher.persistence.TelegramStateEntity;
import com.pm.price_watcher.persistence.TelegramStateRepository;
import com.pm.price_watcher.telegram.FakeTelegramClient.Sent;
import com.pm.price_watcher.telegram.TelegramClient.Update;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The long-poll loop with a fake Telegram client and a stub command handler; the offset is stored in the real
 * telegram_state row (restored after each test).
 */
@SpringBootTest
@ActiveProfiles("local")
class TelegramPollerTests {

	private static final long ALLOWED = 111;
	private static final long OTHER_ALLOWED = 222;
	private static final long STRANGER = 999;

	@Autowired TelegramStateRepository state;
	FakeTelegramClient telegram = new FakeTelegramClient();
	BotCommandHandler echo = text -> {
		if (text.equals("/boom")) {
			throw new IllegalStateException("boom");
		}
		return "echo " + text;
	};
	TelegramPollerImpl poller;
	long originalOffset;

	@BeforeEach
	void setUp() {
		originalOffset = offset();
		setOffset(100);
		poller = new TelegramPollerImpl(telegram, echo, state, List.of(ALLOWED, OTHER_ALLOWED), Duration.ofMillis(10));
	}

	@AfterEach
	void restoreOffset() {
		poller.stop();
		setOffset(originalOffset);
	}

	@Test
	void answersAllowedChatsIgnoresOthersAndStoresTheOffset() {
		telegram.polls.add(List.of(
				new Update(101, ALLOWED, "/list"),
				new Update(102, STRANGER, "/list"),
				new Update(103, OTHER_ALLOWED, "/show 1"),
				new Update(104, ALLOWED, null), // sticker
				new Update(105, null, null))); // not a message
		telegram.polls.add(List.of(new Update(106, ALLOWED, "/help")));

		poller.pollOnce();

		assertThat(telegram.offsets).containsExactly(101L);
		assertThat(telegram.sent).containsExactly(new Sent(ALLOWED, "echo /list"), new Sent(OTHER_ALLOWED, "echo /show 1"));
		assertThat(offset()).isEqualTo(105);

		poller.pollOnce();
		assertThat(telegram.offsets).containsExactly(101L, 106L);
		assertThat(telegram.sent).last().isEqualTo(new Sent(ALLOWED, "echo /help"));
		assertThat(offset()).isEqualTo(106);
	}

	@Test
	void restartContinuesFromTheStoredOffsetAndSkipsHandledUpdates() {
		telegram.polls.add(List.of(new Update(99, ALLOWED, "/old"), new Update(100, ALLOWED, "/old"),
				new Update(101, ALLOWED, "/new")));

		new TelegramPollerImpl(telegram, echo, state, List.of(ALLOWED), Duration.ofMillis(10)).pollOnce();

		assertThat(telegram.offsets).containsExactly(101L);
		assertThat(telegram.sent).containsExactly(new Sent(ALLOWED, "echo /new"));
		assertThat(offset()).isEqualTo(101);
	}

	@Test
	void commandAndReplyFailuresDoNotStopTheRound() {
		telegram.failingChats.add(OTHER_ALLOWED);
		telegram.polls.add(List.of(new Update(101, ALLOWED, "/boom"), new Update(102, OTHER_ALLOWED, "/list"),
				new Update(103, ALLOWED, "/list")));

		poller.pollOnce();

		assertThat(telegram.sent).containsExactly(new Sent(ALLOWED, TelegramPollerImpl.FAILED_REPLY), new Sent(ALLOWED, "echo /list"));
		assertThat(offset()).isEqualTo(103);
	}

	@Test
	void getUpdatesFailureKeepsTheOffset() {
		telegram.polls.add(new TelegramException("getUpdates failed: HttpConnectTimeoutException"));

		assertThatThrownBy(poller::pollOnce).isInstanceOf(TelegramException.class);
		assertThat(offset()).isEqualTo(100);
	}

	@Test
	void backgroundLoopSurvivesErrorsAndStopsCleanly() throws InterruptedException {
		telegram.polls.add(new TelegramException("network down"));
		telegram.polls.add(new TelegramException("network down"));
		telegram.polls.add(List.of(new Update(101, ALLOWED, "/list")));

		poller.start();
		assertThat(poller.isRunning()).isTrue();
		for (int i = 0; i < 200 && telegram.sent.isEmpty(); i++) {
			Thread.sleep(10);
		}
		poller.stop();

		assertThat(poller.isRunning()).isFalse();
		assertThat(telegram.sent).containsExactly(new Sent(ALLOWED, "echo /list"));
		assertThat(offset()).isEqualTo(101);
		int polls = telegram.offsets.size();
		Thread.sleep(50);
		assertThat(telegram.offsets).hasSize(polls); // no polling after stop
	}

	private long offset() {
		return state.findById(TelegramStateEntity.SINGLETON_ID).orElseThrow().getLastUpdateId();
	}

	private void setOffset(long offset) {
		TelegramStateEntity entity = state.findById(TelegramStateEntity.SINGLETON_ID).orElseThrow();
		entity.setLastUpdateId(offset);
		state.save(entity);
	}
}
