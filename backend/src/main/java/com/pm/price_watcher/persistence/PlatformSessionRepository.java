package com.pm.price_watcher.persistence;

import com.pm.price_watcher.domain.Platform;
import org.springframework.data.jpa.repository.JpaRepository;

/** Platform login sessions, keyed by platform. */
public interface PlatformSessionRepository extends JpaRepository<PlatformSessionEntity, Platform> {
}
