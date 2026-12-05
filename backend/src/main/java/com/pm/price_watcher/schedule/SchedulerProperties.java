package com.pm.price_watcher.schedule;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Background jobs under {@code price-watcher.scheduler.*}.
 *
 * @param enabled false runs no background job at all (scheduled checks and daily summary); tests switch it off
 * @param tick    how often the scheduler wakes up to see whether a check run is due (and re-reads the settings)
 */
@Validated
@ConfigurationProperties("price-watcher.scheduler")
public record SchedulerProperties(boolean enabled, @NotNull Duration tick) {
}
