package com.pm.price_watcher.schedule;

import com.pm.price_watcher.persistence.ScheduleSettingsEntity;
import com.pm.price_watcher.persistence.ScheduleSettingsRepository;
import com.pm.price_watcher.web.BadRequestException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;

@Service
public class ScheduleServiceImpl implements ScheduleService {

	private final ScheduleSettingsRepository repository;

	public ScheduleServiceImpl(ScheduleSettingsRepository repository) {
		this.repository = repository;
	}

	@Override
	@Transactional(readOnly = true)
	public ScheduleSettings get() {
		ScheduleSettings s = ScheduleSettings.from(find());
		// Sale mode switches itself off at its end; reported (not stored) so reads never write.
		if (s.saleMode() && s.saleModeUntil() != null && !s.saleModeUntil().isAfter(Instant.now())) {
			return new ScheduleSettings(s.intervalHours(), s.jitterSecondsMin(), s.jitterSecondsMax(), false, null);
		}
		return s;
	}

	@Override
	@Transactional
	public ScheduleSettings update(@Nullable JsonNode body) {
		ScheduleSettings s = parse(body);
		ScheduleSettingsEntity e = find();
		e.setIntervalHours(s.intervalHours());
		e.setJitterSecondsMin(s.jitterSecondsMin());
		e.setJitterSecondsMax(s.jitterSecondsMax());
		e.setSaleMode(s.saleMode());
		e.setSaleModeUntil(s.saleModeUntil());
		return get();
	}

	@Override
	@Transactional(readOnly = true)
	public EffectiveSchedule effective() {
		ScheduleSettings s = get();
		double hours = s.saleMode() ? SALE_MODE_INTERVAL_HOURS : s.intervalHours();
		return new EffectiveSchedule(Duration.ofMillis(Math.round(hours * 3_600_000)), s.jitterSecondsMin(),
				s.jitterSecondsMax(), s.saleMode());
	}

	/** Port of the frontend's scheduleProblem on untyped JSON (wrong types fail the check they belong to). */
	private static ScheduleSettings parse(@Nullable JsonNode body) {
		double interval = number(body, "intervalHours");
		if (!(interval >= MIN_INTERVAL_HOURS && interval <= MAX_INTERVAL_HOURS)) { // NaN fails too
			throw new BadRequestException(BAD_INTERVAL);
		}
		double min = number(body, "jitterSecondsMin");
		double max = number(body, "jitterSecondsMax");
		if (!isWhole(min) || !isWhole(max)) {
			throw new BadRequestException(JITTER_NOT_WHOLE);
		}
		if (min < 0) {
			throw new BadRequestException(JITTER_NEGATIVE);
		}
		if (max < min) {
			throw new BadRequestException(JITTER_ORDER);
		}
		if (max > MAX_JITTER_SECONDS) {
			throw new BadRequestException(JITTER_TOO_LONG);
		}
		JsonNode saleMode = body == null ? null : body.get("saleMode");
		return new ScheduleSettings(interval, (int) min, (int) max, saleMode != null && saleMode.isBoolean()
				&& saleMode.booleanValue(), instant(body == null ? null : body.get("saleModeUntil")));
	}

	/** The field as a number, NaN when missing or not a number. */
	private static double number(@Nullable JsonNode body, String field) {
		JsonNode n = body == null ? null : body.get(field);
		return n != null && n.isNumber() ? n.doubleValue() : Double.NaN;
	}

	private static boolean isWhole(double d) {
		return Double.isFinite(d) && d == Math.rint(d);
	}

	/** Missing or null = no end; otherwise an ISO-8601 instant (UTC or with offset), as the UI sends. */
	private static @Nullable Instant instant(@Nullable JsonNode n) {
		if (n == null || n.isNull()) {
			return null;
		}
		try {
			if (n.isString()) {
				return Instant.parse(n.stringValue());
			}
		} catch (DateTimeParseException e) {
			// fall through
		}
		throw new BadRequestException(BAD_SALE_END);
	}

	private ScheduleSettingsEntity find() {
		return repository.findById(ScheduleSettingsEntity.SINGLETON_ID).orElseThrow();
	}
}
