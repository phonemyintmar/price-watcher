package com.pm.price_watcher.schedule;

import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/** The check schedule singleton (Settings page) and the effective schedule the scheduler reads. */
public interface ScheduleService {

	double MIN_INTERVAL_HOURS = 4;
	double MAX_INTERVAL_HOURS = 6;
	/** Sale mode checks every hour. */
	double SALE_MODE_INTERVAL_HOURS = 1;
	/** Jitter must stay well below the shortest (sale mode) interval. */
	int MAX_JITTER_SECONDS = 900;

	String BAD_INTERVAL = "Interval must be between 4 and 6 hours.";
	String JITTER_NOT_WHOLE = "Jitter 'from' and 'to' must be whole seconds.";
	String JITTER_NEGATIVE = "Jitter 'from' can't be negative.";
	String JITTER_ORDER = "Jitter 'from' must be less than or equal to 'to'.";
	String JITTER_TOO_LONG = "Jitter 'to' can be at most 900 seconds.";
	String BAD_SALE_END = "Sale mode end date is not a valid date.";

	/** Current settings. Sale mode whose end has passed is reported as off (saleMode false, saleModeUntil null). */
	ScheduleSettings get();

	/**
	 * Validates the raw JSON body like the frontend's scheduleProblem (400 with the first failing message, in this
	 * order: interval, whole jitter, negative jitter, jitter order, jitter max, sale end date), stores it and returns
	 * {@link #get()}.
	 */
	ScheduleSettings update(@Nullable JsonNode body);

	/** What the scheduler should use now: hourly while sale mode is active, else the normal interval. */
	EffectiveSchedule effective();
}
