package com.pm.price_watcher.session;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Knobs of {@link MockPlatformSessionManager} ({@code price-watcher.mock-session.*}).
 *
 * @param loginDelay how long a mock login stays LOGIN_IN_PROGRESS before it succeeds
 */
@Validated
@ConfigurationProperties("price-watcher.mock-session")
public record MockSessionProperties(@NotNull Duration loginDelay) {
}
