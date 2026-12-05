package com.pm.price_watcher.web;

import com.pm.price_watcher.schedule.ScheduleService;
import com.pm.price_watcher.schedule.ScheduleSettings;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Check schedule settings singleton (docs/API.md). */
@RestController
@RequestMapping("/api/settings/schedule")
public class ScheduleController {

	private final ScheduleService schedule;

	public ScheduleController(ScheduleService schedule) {
		this.schedule = schedule;
	}

	@GetMapping
	public ScheduleSettings get() {
		return schedule.get();
	}

	/** The body is read as raw JSON so wrong types get the frontend's validation messages, not a parse error. */
	@PutMapping
	public ScheduleSettings update(@RequestBody @Nullable JsonNode body) {
		return schedule.update(body);
	}
}
