package com.pm.price_watcher.persistence;

import com.pm.price_watcher.domain.AlertRuleKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One alert rule of an item; position keeps the saved list order. percent is set for PERCENT_DROP only. */
@Entity
@Table(name = "alert_rule")
@Getter
@Setter
@NoArgsConstructor
public class AlertRuleEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long itemId;

	private int position;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private AlertRuleKind kind;

	private boolean enabled;

	private Double percent;
}
