package com.pm.price_watcher.persistence;

import com.pm.price_watcher.domain.Platform;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** Platform login sessions, keyed by platform. */
public interface PlatformSessionRepository extends JpaRepository<PlatformSessionEntity, Platform> {

	/** Sets every LOGIN_IN_PROGRESS session to NOT_LOGGED_IN; returns how many there were. */
	@Transactional
	@Modifying
	@Query(value = "UPDATE platform_session SET status = 'NOT_LOGGED_IN', login_started_at = NULL "
			+ "WHERE status = 'LOGIN_IN_PROGRESS'", nativeQuery = true)
	int endInterruptedLogins();
}
