package com.pm.price_watcher.persistence;

import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.domain.SessionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Login session of the backend browser for one platform; schema.sql seeds one row per platform. */
@Entity
@Table(name = "platform_session")
@Getter
@Setter
@NoArgsConstructor
public class PlatformSessionEntity {

	@Id
	@Enumerated(EnumType.STRING)
	private Platform platform;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private SessionStatus status;

	private Instant lastVerifiedAt;

	private String accountLabel;

	/** When the current LOGIN_IN_PROGRESS began. */
	private Instant loginStartedAt;
}
