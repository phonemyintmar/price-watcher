package com.pm.price_watcher.session;

import java.util.List;

/**
 * Platform login sessions as the API sees them; state lives in platform_session, the browser work is done by
 * {@link PlatformSessionManager}. A platform name that is not exactly LAZADA, SHOPEE or SHEIN gives a
 * NotFoundException "Unknown platform {name}.".
 */
public interface SessionService {

	/** All three platforms, always (LAZADA, SHOPEE, SHEIN). */
	List<PlatformSession> list();

	/**
	 * Starts a login and returns at once with LOGIN_IN_PROGRESS; the session later becomes LOGGED_IN (or NOT_LOGGED_IN
	 * on failure) by itself, which the frontend sees by polling {@link #list()}. Starting again restarts the login.
	 */
	PlatformSession startLogin(String platform);

	/** Re-checks a LOGGED_IN session: still valid sets lastVerifiedAt = now, otherwise EXPIRED. Other states are returned as they are. */
	PlatformSession verify(String platform);
}
