package com.pm.price_watcher.alert;

import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

import java.util.List;

/**
 * Per-item alert rule configuration. Unknown item id: NotFoundException "Item {id} not found.". Rules are only
 * stored here; the alert engine reads them through {@link #enabledRules(long)}.
 */
public interface AlertRuleService {

	String NOT_A_LIST = "Alert rules must be a list.";
	String BAD_PERCENT = "Percent drop must be between 1% and 90%.";
	double MIN_DROP_PERCENT = 1;
	double MAX_DROP_PERCENT = 90;

	/** The item's rules in saved order; [] when none are stored. */
	List<AlertRule> rules(String itemId);

	/**
	 * Replaces the item's whole rule list with the raw JSON body (validated like the frontend's alertRulesProblem:
	 * a list; known kind; enabled true/false; PERCENT_DROP percent 1..90). Several rules of one kind are allowed.
	 *
	 * @return the saved rules
	 * @throws com.pm.price_watcher.web.BadRequestException with the first problem found
	 */
	List<AlertRule> replace(String itemId, @Nullable JsonNode rules);

	/** The item's enabled rules in saved order (for the alert engine); [] for an unknown item. */
	List<AlertRule> enabledRules(long itemId);
}
