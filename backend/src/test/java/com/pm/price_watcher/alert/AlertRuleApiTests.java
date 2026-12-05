package com.pm.price_watcher.alert;

import com.jayway.jsonpath.JsonPath;
import com.pm.price_watcher.domain.AlertRuleKind;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.scrape.ProductScraper;
import com.pm.price_watcher.scrape.ScrapeResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

/** Alert-rule, snooze, mute and unmute endpoints end to end against the local db (scraper mocked). Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AlertRuleApiTests {

	private static final String LAZADA = "https://www.lazada.co.th/products/test-rules-i123.html";
	private static final String BAD_PERCENT = "Percent drop must be between 1% and 90%.";
	private static final String BAD_SNOOZE = "Snooze for 1 to 365 whole days.";

	@Autowired MockMvcTester mvc;
	@Autowired AlertRuleService ruleService;
	@MockitoBean ProductScraper scraper;

	private String id;

	@BeforeEach
	void addItem() {
		given(scraper.scrape(any(Platform.class), anyString(), any())).willReturn(new ScrapeResult(false, "Test", null, null,
				ItemCategory.OTHER, new BigDecimal("1000"), null, true, List.of()));
		id = JsonPath.read(ok(mvc.post().uri("/api/items").contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\":\"" + LAZADA + "\"}")), "$.id");
	}

	@Test
	void newItemHasTheDefaultRulesAndPercentOnlyOnPercentDrop() {
		String body = ok(mvc.get().uri("/api/items/{id}/alert-rules", id));
		assertThat(JsonPath.<List<String>>read(body, "$[*].kind")).containsExactly("AT_OR_BELOW_TARGET", "PERCENT_DROP",
				"ALL_TIME_LOW", "BACK_IN_STOCK", "PRICE_INCREASE");
		assertThat(JsonPath.<List<Boolean>>read(body, "$[*].enabled")).containsExactly(true, false, true, true, false);
		assertThat(JsonPath.<List<Double>>read(body, "$[*].percent")).containsExactly(10.0); // key absent elsewhere
		assertThat(body).doesNotContain("null");
	}

	@Test
	void putReplacesTheWholeListKeepingOrderAndDuplicates() {
		String rules = """
				[{"kind":"PERCENT_DROP","enabled":true,"percent":35},{"kind":"BACK_IN_STOCK","enabled":false},
				 {"kind":"PERCENT_DROP","enabled":false,"percent":12.5},{"kind":"ALL_TIME_LOW","enabled":true,"percent":5}]""";
		String saved = ok(put(id, rules));
		assertThat(ok(mvc.get().uri("/api/items/{id}/alert-rules", id))).isEqualTo(saved);
		assertThat(JsonPath.<List<String>>read(saved, "$[*].kind"))
				.containsExactly("PERCENT_DROP", "BACK_IN_STOCK", "PERCENT_DROP", "ALL_TIME_LOW");
		assertThat(JsonPath.<List<Double>>read(saved, "$[*].percent")).containsExactly(35.0, 12.5); // dropped on ALL_TIME_LOW

		assertThat(ruleService.enabledRules(Long.parseLong(id))).containsExactly(
				new AlertRule(AlertRuleKind.PERCENT_DROP, true, 35.0), new AlertRule(AlertRuleKind.ALL_TIME_LOW, true, null));

		assertThat(ok(put(id, "[]"))).isEqualTo("[]");
		assertThat(ok(mvc.get().uri("/api/items/{id}/alert-rules", id))).isEqualTo("[]");
		assertThat(ruleService.enabledRules(Long.parseLong(id))).isEmpty();
	}

	@Test
	void percentBoundsAreInclusive() {
		String saved = ok(put(id, "[{\"kind\":\"PERCENT_DROP\",\"enabled\":true,\"percent\":1},"
				+ "{\"kind\":\"PERCENT_DROP\",\"enabled\":true,\"percent\":90}]"));
		assertThat(JsonPath.<List<Double>>read(saved, "$[*].percent")).containsExactly(1.0, 90.0);
	}

	@Test
	void putValidatesLikeTheFrontend() {
		assertError(put(id, "{\"kind\":\"ALL_TIME_LOW\",\"enabled\":true}"), HttpStatus.BAD_REQUEST, "Alert rules must be a list.");
		assertError(put(id, "[{\"kind\":\"NOPE\",\"enabled\":true}]"), HttpStatus.BAD_REQUEST, "Unknown alert rule kind: NOPE.");
		assertError(put(id, "[{\"kind\":\"all_time_low\",\"enabled\":true}]"), HttpStatus.BAD_REQUEST,
				"Unknown alert rule kind: all_time_low.");
		assertError(put(id, "[{\"enabled\":true}]"), HttpStatus.BAD_REQUEST, "Unknown alert rule kind: undefined.");
		assertError(put(id, "[null]"), HttpStatus.BAD_REQUEST, "Unknown alert rule kind: undefined.");
		assertError(put(id, "[{\"kind\":\"ALL_TIME_LOW\"}]"), HttpStatus.BAD_REQUEST, "Alert rule ALL_TIME_LOW needs enabled true/false.");
		assertError(put(id, "[{\"kind\":\"ALL_TIME_LOW\",\"enabled\":\"true\"}]"), HttpStatus.BAD_REQUEST,
				"Alert rule ALL_TIME_LOW needs enabled true/false.");
		for (String percent : List.of("", ",\"percent\":0.9", ",\"percent\":91", ",\"percent\":\"10\"", ",\"percent\":null")) {
			assertError(put(id, "[{\"kind\":\"PERCENT_DROP\",\"enabled\":true" + percent + "}]"), HttpStatus.BAD_REQUEST, BAD_PERCENT);
		}
		// the first bad rule wins and nothing is saved
		assertError(put(id, "[{\"kind\":\"ALL_TIME_LOW\",\"enabled\":true},{\"kind\":\"X\",\"enabled\":true}]"),
				HttpStatus.BAD_REQUEST, "Unknown alert rule kind: X.");
		assertThat(JsonPath.<List<String>>read(ok(mvc.get().uri("/api/items/{id}/alert-rules", id)), "$[*].kind")).hasSize(5);
	}

	@Test
	void unknownItemsAre404() {
		for (String unknown : List.of("999999999", "abc")) {
			assertError(mvc.get().uri("/api/items/{id}/alert-rules", unknown), HttpStatus.NOT_FOUND, "Item " + unknown + " not found.");
			assertError(put(unknown, "[{\"kind\":\"X\"}]"), HttpStatus.NOT_FOUND, "Item " + unknown + " not found.");
			assertError(snooze(unknown, "{\"days\":0}"), HttpStatus.NOT_FOUND, "Item " + unknown + " not found.");
			assertError(mvc.post().uri("/api/items/{id}/mute", unknown), HttpStatus.NOT_FOUND, "Item " + unknown + " not found.");
			assertError(mvc.post().uri("/api/items/{id}/unmute", unknown), HttpStatus.NOT_FOUND, "Item " + unknown + " not found.");
		}
		assertThat(ruleService.enabledRules(999_999_999L)).isEmpty();
	}

	@Test
	void snoozeSetsAnEndTimeInWholeDays() {
		Instant before = Instant.now();
		String body = ok(snooze(id, "{\"days\":3}"));
		Instant until = Instant.parse(JsonPath.read(body, "$.snoozedUntil"));
		assertThat(until).isBetween(before.plus(Duration.ofDays(3)).minusMillis(1), Instant.now().plus(Duration.ofDays(3)));
		assertThat(JsonPath.<Boolean>read(body, "$.muted")).isFalse();
		assertThat(JsonPath.<String>read(ok(mvc.get().uri("/api/items/{id}", id)), "$.snoozedUntil")).isEqualTo(until.toString());

		assertThat(snooze(id, "{\"days\":365}")).hasStatusOk();
		assertThat(snooze(id, "{\"days\":1.0}")).hasStatusOk();
		for (String bad : List.of("{\"days\":0}", "{\"days\":366}", "{\"days\":2.5}", "{\"days\":\"3\"}", "{\"days\":null}", "{}", "[]")) {
			assertError(snooze(id, bad), HttpStatus.BAD_REQUEST, BAD_SNOOZE);
		}
	}

	@Test
	void muteAndSnoozeAreIndependentAndUnmuteClearsBoth() {
		String muted = ok(mvc.post().uri("/api/items/{id}/mute", id));
		assertThat(JsonPath.<Boolean>read(muted, "$.muted")).isTrue();
		assertThat(muted).contains("\"snoozedUntil\":null");

		String snoozed = ok(snooze(id, "{\"days\":2}"));
		assertThat(JsonPath.<Boolean>read(snoozed, "$.muted")).isTrue(); // snoozing keeps the mute
		assertThat(JsonPath.<String>read(snoozed, "$.snoozedUntil")).isNotNull();

		String unmuted = ok(mvc.post().uri("/api/items/{id}/unmute", id));
		assertThat(JsonPath.<Boolean>read(unmuted, "$.muted")).isFalse();
		assertThat(unmuted).contains("\"snoozedUntil\":null");
	}

	// helpers

	private MockMvcTester.MockMvcRequestBuilder put(String itemId, String json) {
		return mvc.put().uri("/api/items/{id}/alert-rules", itemId).contentType(MediaType.APPLICATION_JSON).content(json);
	}

	private MockMvcTester.MockMvcRequestBuilder snooze(String itemId, String json) {
		return mvc.post().uri("/api/items/{id}/snooze", itemId).contentType(MediaType.APPLICATION_JSON).content(json);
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

	private static void assertError(MockMvcTester.MockMvcRequestBuilder request, HttpStatus status, String detail) {
		assertThat(request).hasStatus(status).bodyJson().extractingPath("$.detail").isEqualTo(detail);
	}
}
