package com.pm.price_watcher.schedule;

import com.pm.price_watcher.persistence.ScheduleSettingsEntity;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/** How often items are checked (contract type ScheduleSettings). saleModeUntil is null whenever sale mode is off in the UI. */
public record ScheduleSettings(double intervalHours, int jitterSecondsMin, int jitterSecondsMax, boolean saleMode,
		@Nullable Instant saleModeUntil) {

	static ScheduleSettings from(ScheduleSettingsEntity e) {
		return new ScheduleSettings(e.getIntervalHours(), e.getJitterSecondsMin(), e.getJitterSecondsMax(), e.isSaleMode(),
				e.getSaleModeUntil());
	}
}
