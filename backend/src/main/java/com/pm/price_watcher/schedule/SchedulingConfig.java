package com.pm.price_watcher.schedule;

import com.pm.price_watcher.alert.DailySummaryService;
import com.pm.price_watcher.config.PriceWatcherProperties;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.CronTrigger;

import java.time.LocalTime;

/**
 * Background jobs, each on its own thread: the check tick ({@code price-watcher.scheduler.tick}) on Spring's single
 * scheduler thread (so check runs never overlap), and the daily summary at
 * {@code price-watcher.telegram.daily-summary-time} in {@code price-watcher.zone} on a dedicated "daily-summary"
 * thread, so a long check run can't delay it. {@code price-watcher.scheduler.enabled=false} registers neither (tests).
 */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty(name = "price-watcher.scheduler.enabled", matchIfMissing = true)
public class SchedulingConfig implements SchedulingConfigurer, DisposableBean {

	private final CheckScheduler checks;
	private final DailySummaryService summary;
	private final SchedulerProperties scheduler;
	private final PriceWatcherProperties properties;
	// Not a bean: a TaskScheduler bean would replace Boot's default one and pull the check tick onto this thread too.
	private final ThreadPoolTaskScheduler summaryScheduler = new ThreadPoolTaskScheduler();

	public SchedulingConfig(CheckScheduler checks, DailySummaryService summary, SchedulerProperties scheduler,
			PriceWatcherProperties properties) {
		this.checks = checks;
		this.summary = summary;
		this.scheduler = scheduler;
		this.properties = properties;
	}

	@Override
	public void configureTasks(ScheduledTaskRegistrar registrar) {
		registrar.addFixedDelayTask(checks::runIfDue, scheduler.tick());
		LocalTime at = properties.telegram().dailySummaryTime();
		String cron = "%d %d %d * * *".formatted(at.getSecond(), at.getMinute(), at.getHour());
		summaryScheduler.setThreadNamePrefix("daily-summary-");
		summaryScheduler.initialize();
		summaryScheduler.schedule(summary::send, new CronTrigger(cron, properties.zone()));
	}

	/** Stops the summary thread with the application context (Boot shuts down its own scheduler). */
	@Override
	public void destroy() {
		summaryScheduler.destroy();
	}
}
