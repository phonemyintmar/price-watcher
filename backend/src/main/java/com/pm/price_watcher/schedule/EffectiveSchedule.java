package com.pm.price_watcher.schedule;

import java.time.Duration;

/**
 * The schedule the checker should follow right now: the normal interval, or hourly while sale mode is on and not past
 * its end. Each check run should start after {@code interval} plus a random jitter in
 * [jitterSecondsMin, jitterSecondsMax] seconds.
 */
public record EffectiveSchedule(Duration interval, int jitterSecondsMin, int jitterSecondsMax, boolean saleMode) {
}
