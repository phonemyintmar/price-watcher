package com.pm.price_watcher.session;

import com.pm.price_watcher.domain.Platform;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * MOCK session manager: no browser. REPLACEMENT POINT for Playwright persistent-profile login (see
 * {@link PlatformSessionManager}). Every login succeeds by itself after the configured delay, as
 * "Mock {platform} account" (like the frontend mock), and a logged-in session always verifies as valid.
 */
@Component
public class MockPlatformSessionManager implements PlatformSessionManager {

	private final MockSessionProperties properties;

	public MockPlatformSessionManager(MockSessionProperties properties) {
		this.properties = properties;
	}

	@Override
	public void startLogin(Platform platform, LoginListener listener) {
		String label = "Mock " + platform.name().toLowerCase(Locale.ROOT) + " account";
		CompletableFuture.delayedExecutor(properties.loginDelay().toMillis(), TimeUnit.MILLISECONDS)
				.execute(() -> listener.loggedIn(label));
	}

	@Override
	public boolean isLoggedIn(Platform platform) {
		return true;
	}
}
