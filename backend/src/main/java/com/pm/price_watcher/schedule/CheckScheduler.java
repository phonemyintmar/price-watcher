package com.pm.price_watcher.schedule;

import java.time.Instant;

/**
 * Scheduled checks of every item. Called on every scheduler tick; it decides itself whether a run is due from the
 * current {@link ScheduleService#effective()} settings, so a settings change applies from the next tick.
 */
public interface CheckScheduler {

	/**
	 * Checks every item if the last run started at least interval + jitter ago (jitter drawn once per run, as a
	 * fraction of the current [min, max] range).
	 *
	 * @return whether a run happened
	 */
	boolean runIfDue();

	/** When the next run is due: {@code lastRunAt + interval + (min + round(jitterFraction * (max - min))) seconds}. */
	static Instant nextRunAt(Instant lastRunAt, EffectiveSchedule schedule, double jitterFraction) {
		long jitter = schedule.jitterSecondsMin()
				+ Math.round(jitterFraction * (schedule.jitterSecondsMax() - schedule.jitterSecondsMin()));
		return lastRunAt.plus(schedule.interval()).plusSeconds(jitter);
	}
}
