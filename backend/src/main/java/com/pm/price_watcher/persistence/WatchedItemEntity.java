package com.pm.price_watcher.persistence;

import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Platform;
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

import java.math.BigDecimal;
import java.time.Instant;

/** A watched product (or Shein size). Table: watched_item. Prices are baht. */
@Entity
@Table(name = "watched_item")
@Getter
@Setter
@NoArgsConstructor
public class WatchedItemEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Platform platform;

	/** Canonical url; unique together with variant. */
	@Column(nullable = false)
	private String url;

	private String variant;

	@Column(nullable = false)
	private String title;

	private String imageUrl;

	private String shop;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ItemCategory category;

	private BigDecimal currentPrice;

	private BigDecimal originalPrice;

	private BigDecimal targetPrice;

	private boolean inStock = true;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ListingStatus listingStatus = ListingStatus.ACTIVE;

	private boolean removalDismissed;

	@Column(nullable = false)
	private String notes = "";

	private Instant lastCheckedAt;

	private Instant lastSuccessAt;

	private String lastError;

	private Instant snoozedUntil;

	private boolean muted;

	@Column(nullable = false)
	private Instant createdAt;
}
