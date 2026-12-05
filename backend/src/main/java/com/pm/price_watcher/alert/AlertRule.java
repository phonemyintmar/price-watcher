package com.pm.price_watcher.alert;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pm.price_watcher.domain.AlertRuleKind;
import com.pm.price_watcher.persistence.AlertRuleEntity;
import org.jspecify.annotations.Nullable;

/**
 * One alert rule of an item (contract type AlertRule, discriminated by {@code kind}). percent (1..90) is set for
 * PERCENT_DROP only and left out of the JSON for every other kind.
 */
public record AlertRule(AlertRuleKind kind, boolean enabled,
		@JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Double percent) {

	public static AlertRule from(AlertRuleEntity e) {
		return new AlertRule(e.getKind(), e.isEnabled(), e.getPercent());
	}
}
