package com.pm.price_watcher.schedule;

import com.pm.price_watcher.item.ItemService;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;
import java.util.Random;
import java.util.random.RandomGenerator;

@Service
public class CheckSchedulerImpl implements CheckScheduler {

	private static final Logger log = LoggerFactory.getLogger(CheckSchedulerImpl.class);

	private final ItemService items;
	private final ScheduleService schedule;
	private final Clock clock;
	private final RandomGenerator random;

	/** Start of the last run; null until the first tick. In memory: a restart re-derives it from the items. */
	private @Nullable Instant lastRunAt;
	private double jitterFraction;

	@Autowired
	public CheckSchedulerImpl(ItemService items, ScheduleService schedule) {
		this(items, schedule, Clock.systemUTC(), new Random());
	}

	CheckSchedulerImpl(ItemService items, ScheduleService schedule, Clock clock, RandomGenerator random) {
		this.items = items;
		this.schedule = schedule;
		this.clock = clock;
		this.random = random;
	}

	// synchronized: the scheduler thread never overlaps itself, this also guards a manual call meanwhile
	@Override
	public synchronized boolean runIfDue() {
		Instant now = clock.instant();
		if (lastRunAt == null) {
			lastRunAt = latestCheck(now); // after a restart, continue from the last check instead of checking at once
			jitterFraction = random.nextDouble();
		}
		if (now.isBefore(CheckScheduler.nextRunAt(lastRunAt, schedule.effective(), jitterFraction))) {
			return false;
		}
		lastRunAt = now;
		jitterFraction = random.nextDouble();
		int count = items.checkAll().size(); // one transaction per item; failures are logged per item
		log.info("Scheduled check of {} item(s) done", count);
		return true;
	}

	/** Most recent lastCheckedAt of any item, or now when nothing was ever checked. */
	private Instant latestCheck(Instant now) {
		return items.list().stream().map(WatchedItem::lastCheckedAt).filter(Objects::nonNull)
				.max(Comparator.naturalOrder()).orElse(now);
	}
}
