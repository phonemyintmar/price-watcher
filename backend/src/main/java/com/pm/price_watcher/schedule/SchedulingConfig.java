package com.pm.price_watcher.schedule;

import com.pm.price_watcher.alert.DailySummaryService;
import com.pm.price_watcher.config.PriceWatcherProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.CronTrigger;

import java.time.LocalTime;

/**
 * Background jobs, all on Spring's single scheduler thread (so they never overlap): the check tick
 * ({@code price-watcher.scheduler.tick}) and the daily summary at {@code price-watcher.telegram.daily-summary-time} in
 * {@code price-watcher.zone}. {@code price-watcher.scheduler.enabled=false} registers neither (tests).
 */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty(name = "price-watcher.scheduler.enabled", matchIfMissing = true)
public class SchedulingConfig implements SchedulingConfigurer {

	private final CheckScheduler checks;
	private final DailySummaryService summary;
	private final SchedulerProperties scheduler;
	private final PriceWatcherProperties properties;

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
		registrar.addTriggerTask(summary::send, new CronTrigger(cron, properties.zone()));
	}
}
