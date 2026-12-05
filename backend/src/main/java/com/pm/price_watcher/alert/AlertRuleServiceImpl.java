package com.pm.price_watcher.alert;

import com.pm.price_watcher.domain.AlertRuleKind;
import com.pm.price_watcher.item.ItemService;
import com.pm.price_watcher.persistence.AlertRuleEntity;
import com.pm.price_watcher.persistence.AlertRuleRepository;
import com.pm.price_watcher.web.BadRequestException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class AlertRuleServiceImpl implements AlertRuleService {

	private final ItemService items;
	private final AlertRuleRepository repository;

	public AlertRuleServiceImpl(ItemService items, AlertRuleRepository repository) {
		this.items = items;
		this.repository = repository;
	}

	@Override
	@Transactional(readOnly = true)
	public List<AlertRule> rules(String itemId) {
		long id = Long.parseLong(items.get(itemId).id());
		return repository.findByItem(id).stream().map(AlertRule::from).toList();
	}

	@Override
	@Transactional
	public List<AlertRule> replace(String itemId, @Nullable JsonNode body) {
		long id = Long.parseLong(items.get(itemId).id()); // 404 before 400, like the frontend mock
		List<AlertRule> rules = parse(body);
		repository.deleteByItem(id);
		List<AlertRuleEntity> entities = new ArrayList<>();
		for (int i = 0; i < rules.size(); i++) {
			AlertRuleEntity e = new AlertRuleEntity();
			e.setItemId(id);
			e.setPosition(i);
			e.setKind(rules.get(i).kind());
			e.setEnabled(rules.get(i).enabled());
			e.setPercent(rules.get(i).percent());
			entities.add(e);
		}
		repository.saveAll(entities);
		return rules;
	}

	@Override
	@Transactional(readOnly = true)
	public List<AlertRule> enabledRules(long itemId) {
		return repository.findByItem(itemId).stream().filter(AlertRuleEntity::isEnabled).map(AlertRule::from).toList();
	}

	/** Validates untyped JSON with the frontend's messages; percent is dropped from kinds that don't use it. */
	private static List<AlertRule> parse(@Nullable JsonNode body) {
		if (body == null || !body.isArray()) {
			throw new BadRequestException(NOT_A_LIST);
		}
		List<AlertRule> rules = new ArrayList<>();
		for (JsonNode node : body.values()) {
			AlertRuleKind kind = kind(node);
			JsonNode enabled = node.get("enabled");
			if (enabled == null || !enabled.isBoolean()) {
				throw new BadRequestException("Alert rule " + kind + " needs enabled true/false.");
			}
			Double percent = null;
			if (kind == AlertRuleKind.PERCENT_DROP) {
				JsonNode p = node.get("percent");
				if (p == null || !p.isNumber() || !Double.isFinite(p.doubleValue())
						|| p.doubleValue() < MIN_DROP_PERCENT || p.doubleValue() > MAX_DROP_PERCENT) {
					throw new BadRequestException(BAD_PERCENT);
				}
				percent = p.doubleValue();
			}
			rules.add(new AlertRule(kind, enabled.booleanValue(), percent));
		}
		return rules;
	}

	private static AlertRuleKind kind(JsonNode rule) {
		JsonNode kind = rule.isObject() ? rule.get("kind") : null;
		if (kind != null && kind.isString()) {
			String name = kind.stringValue();
			if (Arrays.stream(AlertRuleKind.values()).anyMatch(k -> k.name().equals(name))) {
				return AlertRuleKind.valueOf(name);
			}
		}
		// same text as the frontend's String(rule?.kind)
		String shown = kind == null ? "undefined" : kind.isString() ? kind.stringValue() : kind.toString();
		throw new BadRequestException("Unknown alert rule kind: " + shown + ".");
	}
}
