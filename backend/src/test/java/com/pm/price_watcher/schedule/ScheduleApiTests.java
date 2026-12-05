package com.pm.price_watcher.schedule;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Schedule settings endpoints and the effective schedule, against the local db. Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ScheduleApiTests {

	@Autowired MockMvcTester mvc;
	@Autowired ScheduleService schedule;

	@Test
	void defaultsAreSeeded() {
		assertThat(ok(mvc.get().uri("/api/settings/schedule"))).isEqualTo(
				"{\"intervalHours\":5.0,\"jitterSecondsMin\":30,\"jitterSecondsMax\":300,\"saleMode\":false,\"saleModeUntil\":null}");
		assertThat(schedule.effective()).isEqualTo(new EffectiveSchedule(Duration.ofHours(5), 30, 300, false));
	}

	@Test
	void putStoresFractionalIntervalAndBoundsAreInclusive() {
		String saved = ok(put(body("4.5", "0", "900", "false", "null")));
		assertThat(ok(mvc.get().uri("/api/settings/schedule"))).isEqualTo(saved);
		assertThat(JsonPath.<Double>read(saved, "$.intervalHours")).isEqualTo(4.5);
		assertThat(schedule.effective()).isEqualTo(new EffectiveSchedule(Duration.ofMinutes(270), 0, 900, false));

		ok(put(body("4", "5", "5", "false", "null")));
		ok(put(body("6", "0", "0", "false", "null")));
		assertThat(schedule.get().intervalHours()).isEqualTo(6);
	}

	@Test
	void saleModeIsHourlyUntilItsEnd() {
		Instant until = Instant.now().plus(Duration.ofDays(2)).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
		String saved = ok(put(body("5", "30", "300", "true", "\"" + until + "\"")));
		assertThat(JsonPath.<Boolean>read(saved, "$.saleMode")).isTrue();
		assertThat(JsonPath.<String>read(saved, "$.saleModeUntil")).isEqualTo(until.toString());
		assertThat(schedule.effective()).isEqualTo(new EffectiveSchedule(Duration.ofHours(1), 30, 300, true));

		// no end date = on until switched off
		ok(put(body("5", "30", "300", "true", "null")));
		assertThat(schedule.effective().interval()).isEqualTo(Duration.ofHours(1));

		// offsets are accepted (stored as the same instant)
		String offset = ok(put(body("5", "30", "300", "true", "\"2999-12-31T23:59:59+07:00\"")));
		assertThat(JsonPath.<String>read(offset, "$.saleModeUntil")).isEqualTo("2999-12-31T16:59:59Z");
	}

	@Test
	void expiredSaleModeReadsAsOff() {
		String saved = ok(put(body("5", "30", "300", "true", "\"2020-01-01T00:00:00Z\"")));
		assertThat(JsonPath.<Boolean>read(saved, "$.saleMode")).isFalse();
		assertThat(saved).contains("\"saleModeUntil\":null");
		assertThat(schedule.effective()).isEqualTo(new EffectiveSchedule(Duration.ofHours(5), 30, 300, false));
	}

	@Test
	void validationMessagesInTheFrontendsOrder() {
		String before = ok(mvc.get().uri("/api/settings/schedule"));
		String interval = "Interval must be between 4 and 6 hours.";
		for (String bad : new String[] {"3.99", "6.01", "\"5\"", "null"}) {
			assertError(put(body(bad, "30", "300", "false", "null")), interval);
		}
		assertError(put("{\"jitterSecondsMin\":30,\"jitterSecondsMax\":300,\"saleMode\":false,\"saleModeUntil\":null}"), interval);
		assertError(put(body("7", "-1", "2.5", "false", "\"x\"")), interval); // first problem wins
		assertError(put(body("5", "2.5", "300", "false", "null")), "Jitter 'from' and 'to' must be whole seconds.");
		assertError(put(body("5", "30", "\"300\"", "false", "null")), "Jitter 'from' and 'to' must be whole seconds.");
		assertError(put(body("5", "-1", "300", "false", "null")), "Jitter 'from' can't be negative.");
		assertError(put(body("5", "301", "300", "false", "null")), "Jitter 'from' must be less than or equal to 'to'.");
		assertError(put(body("5", "30", "901", "false", "null")), "Jitter 'to' can be at most 900 seconds.");
		assertError(put(body("5", "30", "300", "true", "\"next friday\"")), "Sale mode end date is not a valid date.");
		assertError(put(body("5", "30", "300", "true", "123")), "Sale mode end date is not a valid date.");
		assertThat(ok(mvc.get().uri("/api/settings/schedule"))).isEqualTo(before);
	}

	// helpers

	private static String body(String interval, String min, String max, String saleMode, String until) {
		return "{\"intervalHours\":" + interval + ",\"jitterSecondsMin\":" + min + ",\"jitterSecondsMax\":" + max
				+ ",\"saleMode\":" + saleMode + ",\"saleModeUntil\":" + until + "}";
	}

	private MockMvcTester.MockMvcRequestBuilder put(String json) {
		return mvc.put().uri("/api/settings/schedule").contentType(MediaType.APPLICATION_JSON).content(json);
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

	private static void assertError(MockMvcTester.MockMvcRequestBuilder request, String detail) {
		assertThat(request).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail").isEqualTo(detail);
	}
}
