package com.pm.price_watcher.session;

import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.domain.SessionStatus;
import com.pm.price_watcher.persistence.PlatformSessionEntity;
import com.pm.price_watcher.persistence.PlatformSessionRepository;
import com.pm.price_watcher.web.NotFoundException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

@Service
public class SessionServiceImpl implements SessionService {

	private static final Logger log = LoggerFactory.getLogger(SessionServiceImpl.class);

	private final PlatformSessionRepository repository;
	private final PlatformSessionManager manager;
	private final TransactionTemplate tx;

	public SessionServiceImpl(PlatformSessionRepository repository, PlatformSessionManager manager, TransactionTemplate tx) {
		this.repository = repository;
		this.manager = manager;
		this.tx = tx;
	}

	@Override
	@Transactional(readOnly = true)
	public List<PlatformSession> list() {
		return repository.findAll().stream().map(PlatformSession::from)
				.sorted((a, b) -> a.platform().compareTo(b.platform())).toList();
	}

	// Not @Transactional: the LOGIN_IN_PROGRESS row must be committed before the manager can report the outcome.
	@Override
	public PlatformSession startLogin(String platform) {
		PlatformSessionEntity session = find(platform);
		session.setStatus(SessionStatus.LOGIN_IN_PROGRESS);
		session.setLoginStartedAt(now());
		PlatformSession started = PlatformSession.from(repository.save(session));
		Platform p = session.getPlatform();
		manager.startLogin(p, new PlatformSessionManager.LoginListener() {
			@Override
			public void loggedIn(@Nullable String accountLabel) {
				finishLogin(p, SessionStatus.LOGGED_IN, accountLabel);
			}

			@Override
			public void failed() {
				finishLogin(p, SessionStatus.NOT_LOGGED_IN, null);
			}
		});
		return started;
	}

	@Override
	@Transactional
	public PlatformSession verify(String platform) {
		PlatformSessionEntity session = find(platform);
		if (session.getStatus() == SessionStatus.LOGGED_IN) {
			if (manager.isLoggedIn(session.getPlatform())) {
				session.setLastVerifiedAt(now());
			} else {
				session.setStatus(SessionStatus.EXPIRED);
			}
		}
		return PlatformSession.from(session);
	}

	/** A login in progress when the app stopped can never finish (its browser is gone), so it ends as NOT_LOGGED_IN. */
	@EventListener(ApplicationReadyEvent.class)
	void endInterruptedLogins() {
		int ended = repository.endInterruptedLogins();
		if (ended > 0) {
			log.info("Ended {} login(s) that were in progress when the app stopped", ended);
		}
	}

	/** Records the manager's outcome, unless the login was ended meanwhile (e.g. by a restart). */
	private void finishLogin(Platform platform, SessionStatus status, @Nullable String accountLabel) {
		tx.executeWithoutResult(t -> {
			PlatformSessionEntity session = repository.findById(platform).orElseThrow();
			if (session.getStatus() != SessionStatus.LOGIN_IN_PROGRESS) {
				return;
			}
			session.setStatus(status);
			session.setLoginStartedAt(null);
			if (status == SessionStatus.LOGGED_IN) {
				session.setLastVerifiedAt(now());
				if (accountLabel != null) {
					session.setAccountLabel(accountLabel);
				}
			}
		});
	}

	private PlatformSessionEntity find(String platform) {
		return Arrays.stream(Platform.values()).filter(p -> p.name().equals(platform)).findFirst()
				.flatMap(repository::findById)
				.orElseThrow(() -> new NotFoundException("Unknown platform " + platform + "."));
	}

	private static Instant now() {
		return Instant.now().truncatedTo(ChronoUnit.MILLIS);
	}
}
