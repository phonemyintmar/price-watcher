package com.pm.price_watcher.schedule;

import com.pm.price_watcher.item.ItemService;
import com.pm.price_watcher.item.WatchedItem;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Platform;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** When scheduled check runs are due (interval + jitter, sale mode, settings re-read every tick). */
class CheckSchedulerTests {

	private static final Instant T0 = Instant.parse("2026-12-05T00:00:00Z");
	private static final EffectiveSchedule NORMAL = new EffectiveSchedule(Duration.ofHours(5), 30, 300, false);
	private static final EffectiveSchedule SALE = new EffectiveSchedule(Duration.ofHours(1), 30, 300, true);

	@Test
	void nextRunIsIntervalPlusJitterWithinTheRange() {
		assertThat(CheckScheduler.nextRunAt(T0, NORMAL, 0)).isEqualTo(T0.plusSeconds(5 * 3600 + 30));
		assertThat(CheckScheduler.nextRunAt(T0, NORMAL, 1)).isEqualTo(T0.plusSeconds(5 * 3600 + 300));
		assertThat(CheckScheduler.nextRunAt(T0, NORMAL, 0.5)).isEqualTo(T0.plusSeconds(5 * 3600 + 165));
		assertThat(CheckScheduler.nextRunAt(T0, new EffectiveSchedule(Duration.ofMinutes(270), 0, 0, false), 0.7))
				.isEqualTo(T0.plus(Duration.ofMinutes(270))); // 4.5 h, no jitter
		assertThat(CheckScheduler.nextRunAt(T0, SALE, 0)).isEqualTo(T0.plusSeconds(3600 + 30));
	}

	@Test
	void runsWhenDueReReadingTheSettingsEveryTick() {
		MutableClock clock = new MutableClock(T0);
		ItemService items = mock(ItemService.class);
		ScheduleService schedule = mock(ScheduleService.class);
		given(items.list()).willReturn(List.of());
		given(schedule.effective()).willReturn(NORMAL);
		CheckSchedulerImpl scheduler = new CheckSchedulerImpl(items, schedule, clock, fixedJitter(0));

		assertThat(scheduler.runIfDue()).isFalse(); // nothing ever checked: first run one interval after start
		clock.now = T0.plusSeconds(5 * 3600 + 29);
		assertThat(scheduler.runIfDue()).isFalse();
		clock.now = T0.plusSeconds(5 * 3600 + 30);
		assertThat(scheduler.runIfDue()).isTrue();
		verify(items, times(1)).checkAll();

		Instant lastRun = clock.now;
		clock.now = lastRun.plusSeconds(3600 + 30);
		assertThat(scheduler.runIfDue()).isFalse(); // normal interval
		given(schedule.effective()).willReturn(SALE); // sale mode switched on meanwhile: applies on this tick
		assertThat(scheduler.runIfDue()).isTrue();
		verify(items, times(2)).checkAll();
	}

	@Test
	void afterARestartTheFirstRunFollowsTheLatestCheck() {
		MutableClock clock = new MutableClock(T0);
		ItemService items = mock(ItemService.class);
		ScheduleService schedule = mock(ScheduleService.class);
		given(items.list()).willReturn(List.of(checkedAt(T0.minusSeconds(6 * 3600)), checkedAt(null),
				checkedAt(T0.minusSeconds(5 * 3600 + 10))));
		given(schedule.effective()).willReturn(NORMAL);
		CheckSchedulerImpl scheduler = new CheckSchedulerImpl(items, schedule, clock, fixedJitter(0));

		assertThat(scheduler.runIfDue()).isFalse(); // latest check 5h10s ago, due at 5h30s
		verify(items, never()).checkAll();
		clock.now = T0.plusSeconds(20);
		assertThat(scheduler.runIfDue()).isTrue();
	}

	private static WatchedItem checkedAt(Instant lastCheckedAt) {
		return new WatchedItem("1", Platform.LAZADA, "u", "t", null, null, ItemCategory.OTHER, null, null, null, null, true,
				ListingStatus.ACTIVE, false, "", lastCheckedAt, null, null, null, false, T0.minusSeconds(86_400));
	}

	private static RandomGenerator fixedJitter(double fraction) {
		return new RandomGenerator() {
			@Override
			public long nextLong() {
				return 0;
			}

			@Override
			public double nextDouble() {
				return fraction;
			}
		};
	}

	private static final class MutableClock extends Clock {
		Instant now;

		MutableClock(Instant now) {
			this.now = now;
		}

		@Override
		public Instant instant() {
			return now;
		}

		@Override
		public java.time.ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(java.time.ZoneId zone) {
			return this;
		}
	}
}
