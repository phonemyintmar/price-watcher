package com.pm.price_watcher.schedule;

import com.pm.price_watcher.alert.DailySummaryService;
import com.pm.price_watcher.config.PriceWatcherProperties;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/** The daily summary runs on its own thread, so a long (here: blocked) check run can't delay it. */
class SchedulingConfigTests {

	private static final ZoneId ZONE = ZoneId.of("Asia/Bangkok");

	@Test
	void dailySummaryFiresWhileACheckRunIsStillBusy() throws Exception {
		CountDownLatch checkStarted = new CountDownLatch(1);
		CountDownLatch releaseCheck = new CountDownLatch(1);
		CountDownLatch summarySent = new CountDownLatch(1);
		AtomicReference<Thread> checkThread = new AtomicReference<>();
		AtomicReference<Thread> summaryThread = new AtomicReference<>();

		CheckScheduler checks = () -> {
			checkThread.set(Thread.currentThread());
			checkStarted.countDown();
			try {
				releaseCheck.await(); // a check run that doesn't finish until the test lets it
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			return true;
		};
		DailySummaryService summary = mock(DailySummaryService.class);
		doAnswer(invocation -> {
			summaryThread.set(Thread.currentThread());
			summarySent.countDown();
			return null;
		}).when(summary).send();
		// Cron has second precision: 1-2 s from now, so the summary is due while the check is blocked.
		LocalTime summaryAt = LocalTime.now(ZONE).plusSeconds(2).withNano(0);
		PriceWatcherProperties properties = new PriceWatcherProperties(ZONE,
				new PriceWatcherProperties.Cors(List.of()),
				new PriceWatcherProperties.Telegram("", List.of(), summaryAt));
		SchedulingConfig config = new SchedulingConfig(checks, summary,
				new SchedulerProperties(true, Duration.ofMinutes(1)), properties);

		// Same shape as Boot's default: one "scheduling-1" thread for the registrar's tasks.
		ThreadPoolTaskScheduler bootScheduler = new ThreadPoolTaskScheduler();
		bootScheduler.setThreadNamePrefix("scheduling-");
		bootScheduler.initialize();
		ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();
		registrar.setTaskScheduler(bootScheduler);
		try {
			config.configureTasks(registrar);
			registrar.afterPropertiesSet(); // schedules the check tick (first run immediately)

			assertThat(checkStarted.await(5, TimeUnit.SECONDS)).isTrue();
			assertThat(summarySent.await(5, TimeUnit.SECONDS)).isTrue();
			assertThat(releaseCheck.getCount()).isEqualTo(1); // the check was still running
			assertThat(checkThread.get().getName()).startsWith("scheduling-");
			assertThat(summaryThread.get().getName()).startsWith("daily-summary-");
		} finally {
			releaseCheck.countDown();
			registrar.destroy();
			bootScheduler.destroy();
			config.destroy();
		}
		summaryThread.get().join(Duration.ofSeconds(5));
		assertThat(summaryThread.get().isAlive()).isFalse(); // shut down with the context, no lingering thread
	}
}
