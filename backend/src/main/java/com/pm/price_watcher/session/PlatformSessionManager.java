package com.pm.price_watcher.session;

import com.pm.price_watcher.domain.Platform;
import org.jspecify.annotations.Nullable;

/**
 * Drives the backend's own browser for platform logins. REPLACEMENT POINT: the only implementation is
 * {@link MockPlatformSessionManager}; the real one opens a Playwright persistent browser profile per platform (the same
 * profile the real scraper uses) and lets the user log in there. See docs/CHECK_PIPELINE.md "What must be replaced later".
 * Session state is persisted by {@link SessionService}; implementations only report outcomes.
 */
public interface PlatformSessionManager {

	/**
	 * Opens the platform's login page for the user and returns at once (never blocks until the user is done).
	 * Reports the outcome later, from any thread, through exactly one call on {@code listener}. A second call while a
	 * login is open should reuse that login window.
	 */
	void startLogin(Platform platform, LoginListener listener);

	/** Whether the stored browser profile is still logged in to the platform (e.g. open an account page). */
	boolean isLoggedIn(Platform platform);

	/** Outcome of {@link #startLogin}. */
	interface LoginListener {

		/** @param accountLabel which account is logged in (shown in Settings), null if unknown */
		void loggedIn(@Nullable String accountLabel);

		/** Login abandoned, timed out or the browser could not be opened. */
		void failed();
	}
}
