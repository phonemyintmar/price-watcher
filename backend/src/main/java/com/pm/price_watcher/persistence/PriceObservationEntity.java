package com.pm.price_watcher.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** One check result of an item. price is null when the check found no price. */
@Entity
@Table(name = "price_observation")
@Getter
@Setter
@NoArgsConstructor
public class PriceObservationEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long itemId;

	@Column(nullable = false)
	private Instant observedAt;

	private BigDecimal price;

	private boolean inStock;
}
