package com.pm.price_watcher.session;

import com.jayway.jsonpath.JsonPath;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.persistence.PlatformSessionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.willReturn;

/**
 * Session endpoints with the mock session manager (short login delay). Logins finish on another thread and commit, so
 * these tests do not roll back: the platform_session rows are saved before and restored after each test.
 */
@SpringBootTest(properties = "price-watcher.mock-session.login-delay=1s")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class SessionApiTests {

	@Autowired MockMvcTester mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired PlatformSessionRepository repository;
	@MockitoSpyBean PlatformSessionManager manager;

	private List<Map<String, Object>> saved;

	@BeforeEach
	void saveRows() {
		saved = jdbc.queryForList("SELECT * FROM platform_session");
		jdbc.update("UPDATE platform_session SET status = 'NOT_LOGGED_IN', last_verified_at = NULL, account_label = NULL, "
				+ "login_started_at = NULL");
	}

	@AfterEach
	void restoreRows() {
		for (Map<String, Object> row : saved) {
			jdbc.update("UPDATE platform_session SET status = ?, last_verified_at = ?, account_label = ?, login_started_at = ? "
							+ "WHERE platform = ?", row.get("status"), row.get("last_verified_at"), row.get("account_label"),
					row.get("login_started_at"), row.get("platform"));
		}
	}

	@Test
	void listAlwaysHasAllThreePlatforms() {
		String body = ok(mvc.get().uri("/api/sessions"));
		assertThat(JsonPath.<List<String>>read(body, "$[*].platform")).containsExactly("LAZADA", "SHOPEE", "SHEIN");
		assertThat(body).isEqualTo("[" + String.join(",", List.of("LAZADA", "SHOPEE", "SHEIN").stream().map(p ->
				"{\"platform\":\"" + p + "\",\"status\":\"NOT_LOGGED_IN\",\"lastVerifiedAt\":null,\"accountLabel\":null}").toList())
				+ "]");
	}

	@Test
	void loginReturnsInProgressAtOnceAndFinishesByItself() throws InterruptedException {
		String started = ok(mvc.post().uri("/api/sessions/SHOPEE/login"));
		assertThat(started).isEqualTo(
				"{\"platform\":\"SHOPEE\",\"status\":\"LOGIN_IN_PROGRESS\",\"lastVerifiedAt\":null,\"accountLabel\":null}");
		assertThat(JsonPath.<String>read(ok(mvc.get().uri("/api/sessions")), "$[1].status")).isEqualTo("LOGIN_IN_PROGRESS");

		String done = pollUntilSettled("$[1]");
		assertThat(JsonPath.<String>read(done, "$[1].status")).isEqualTo("LOGGED_IN");
		assertThat(JsonPath.<String>read(done, "$[1].accountLabel")).isEqualTo("Mock shopee account");
		Instant firstVerified = Instant.parse(JsonPath.read(done, "$[1].lastVerifiedAt"));
		assertThat(JsonPath.<String>read(done, "$[0].status")).isEqualTo("NOT_LOGGED_IN"); // others untouched

		Thread.sleep(5);
		String verified = ok(mvc.post().uri("/api/sessions/SHOPEE/verify"));
		assertThat(JsonPath.<String>read(verified, "$.status")).isEqualTo("LOGGED_IN");
		assertThat(Instant.parse(JsonPath.read(verified, "$.lastVerifiedAt"))).isAfter(firstVerified);
	}

	@Test
	void verifyLeavesOtherStatesAloneAndExpiresAnInvalidSession() {
		assertThat(ok(mvc.post().uri("/api/sessions/LAZADA/verify"))).isEqualTo(
				"{\"platform\":\"LAZADA\",\"status\":\"NOT_LOGGED_IN\",\"lastVerifiedAt\":null,\"accountLabel\":null}");

		jdbc.update("UPDATE platform_session SET status = 'LOGGED_IN', account_label = 'Family account', "
				+ "last_verified_at = '2026-01-01T00:00:00Z' WHERE platform = 'LAZADA'");
		willReturn(false).given(manager).isLoggedIn(Platform.LAZADA);
		assertThat(ok(mvc.post().uri("/api/sessions/LAZADA/verify"))).isEqualTo("{\"platform\":\"LAZADA\",\"status\":\"EXPIRED\","
				+ "\"lastVerifiedAt\":\"2026-01-01T00:00:00Z\",\"accountLabel\":\"Family account\"}");
		assertThat(JsonPath.<String>read(ok(mvc.get().uri("/api/sessions")), "$[0].status")).isEqualTo("EXPIRED");
	}

	@Test
	void aLoginEndedByARestartIsNotRevivedByTheLateOutcome() throws InterruptedException {
		ok(mvc.post().uri("/api/sessions/SHEIN/login"));
		assertThat(repository.endInterruptedLogins()).isOne();
		Thread.sleep(1500);
		assertThat(ok(mvc.get().uri("/api/sessions"))).contains(
				"{\"platform\":\"SHEIN\",\"status\":\"NOT_LOGGED_IN\",\"lastVerifiedAt\":null,\"accountLabel\":null}");
	}

	@Test
	void unknownPlatformIs404() {
		for (String path : List.of("/api/sessions/AMAZON/login", "/api/sessions/AMAZON/verify")) {
			assertThat(mvc.post().uri(path)).hasStatus(HttpStatus.NOT_FOUND).bodyJson().extractingPath("$.detail")
					.isEqualTo("Unknown platform AMAZON.");
		}
		assertThat(mvc.post().uri("/api/sessions/lazada/login")).hasStatus(HttpStatus.NOT_FOUND); // names are upper case
	}

	/** Polls GET /api/sessions like the Settings page until the session at {@code path} is no longer in progress. */
	private String pollUntilSettled(String path) throws InterruptedException {
		for (int i = 0; i < 50; i++) {
			String body = ok(mvc.get().uri("/api/sessions"));
			if (!"LOGIN_IN_PROGRESS".equals(JsonPath.read(body, path + ".status"))) {
				return body;
			}
			Thread.sleep(100);
		}
		throw new AssertionError("login did not finish");
	}

	private static String ok(MockMvcTester.MockMvcRequestBuilder request) {
		MvcTestResult result = request.exchange();
		assertThat(result).hasStatusOk();
		try {
			return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
		} catch (java.io.UnsupportedEncodingException e) {
			throw new IllegalStateException(e);
		}
	}
}
