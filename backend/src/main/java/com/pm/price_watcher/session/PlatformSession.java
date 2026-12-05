package com.pm.price_watcher.session;

import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.domain.SessionStatus;
import com.pm.price_watcher.persistence.PlatformSessionEntity;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/** Login state of the backend browser for one platform (contract type PlatformSession). */
public record PlatformSession(Platform platform, SessionStatus status, @Nullable Instant lastVerifiedAt,
		@Nullable String accountLabel) {

	public static PlatformSession from(PlatformSessionEntity e) {
		return new PlatformSession(e.getPlatform(), e.getStatus(), e.getLastVerifiedAt(), e.getAccountLabel());
	}
}
