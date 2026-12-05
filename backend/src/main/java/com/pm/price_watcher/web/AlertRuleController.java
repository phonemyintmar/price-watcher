package com.pm.price_watcher.web;

import com.pm.price_watcher.alert.AlertRule;
import com.pm.price_watcher.alert.AlertRuleService;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.List;

/** Alert rules of an item (docs/API.md). PUT takes the whole list as a bare JSON array and replaces it. */
@RestController
@RequestMapping("/api/items/{id}/alert-rules")
public class AlertRuleController {

	private final AlertRuleService rules;

	public AlertRuleController(AlertRuleService rules) {
		this.rules = rules;
	}

	@GetMapping
	public List<AlertRule> get(@PathVariable String id) {
		return rules.rules(id);
	}

	/** The body is read as raw JSON so a wrong shape gets the frontend's validation messages, not a parse error. */
	@PutMapping
	public List<AlertRule> replace(@PathVariable String id, @RequestBody @Nullable JsonNode body) {
		return rules.replace(id, body);
	}
}
