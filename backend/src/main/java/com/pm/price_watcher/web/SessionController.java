package com.pm.price_watcher.web;

import com.pm.price_watcher.session.PlatformSession;
import com.pm.price_watcher.session.SessionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Backend browser login sessions per platform (docs/API.md). The frontend polls the list while a login is in progress. */
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

	private final SessionService sessions;

	public SessionController(SessionService sessions) {
		this.sessions = sessions;
	}

	@GetMapping
	public List<PlatformSession> list() {
		return sessions.list();
	}

	/** Platform is the upper-case name; anything else is 404 "Unknown platform X." like the frontend mock. */
	@PostMapping("/{platform}/login")
	public PlatformSession login(@PathVariable String platform) {
		return sessions.startLogin(platform);
	}

	@PostMapping("/{platform}/verify")
	public PlatformSession verify(@PathVariable String platform) {
		return sessions.verify(platform);
	}
}
