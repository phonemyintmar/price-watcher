package com.pm.price_watcher.compare;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Compare-group endpoints end to end against the local db; items are inserted directly. Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class CompareGroupApiTests {

	@Autowired MockMvcTester mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired EntityManager em;

	@Test
	void createTrimsDeduplicatesAndComputesCheapestWithTies() {
		String a = item("LAZADA", "ELECTRONICS", "1290.00", true, "ACTIVE");
		String b = item("SHOPEE", "ELECTRONICS", "1290", true, "ACTIVE");
		String c = item("SHOPEE", "ELECTRONICS", "1500", true, "ACTIVE");
		String body = ok(post(json("  AirPods  ", a, b, c, a)));

		assertThat(JsonPath.<Object>read(body, "$.id")).isInstanceOf(String.class);
		assertThat(JsonPath.<String>read(body, "$.name")).isEqualTo("AirPods");
		assertThat(JsonPath.<List<String>>read(body, "$.itemIds")).containsExactly(a, b, c);
		assertThat(body).contains("\"price\":1290,"); // plain number, no trailing zeros
		assertThat(JsonPath.<List<String>>read(body, "$.cheapest.itemIds")).containsExactly(a, b);

		String list = ok(mvc.get().uri("/api/compare-groups"));
		assertThat(list).contains(body);
	}

	@Test
	void cheapestSkipsUnbuyableItemsAndIsRecomputedOnRead() {
		String outOfStock = item("LAZADA", "HOME", "10", false, "ACTIVE");
		String removed = item("LAZADA", "HOME", "20", true, "REMOVED");
		String broken = item("LAZADA", "HOME", "30", true, "PARSER_BROKEN");
		String noPrice = item("LAZADA", "HOME", null, true, "ACTIVE");
		String buyable = item("SHOPEE", "HOME", "500", true, "ACTIVE");
		String id = JsonPath.read(ok(post(json("Lamp", outOfStock, removed, broken, noPrice, buyable))), "$.id");
		assertThat(JsonPath.<List<String>>read(group(id), "$.cheapest.itemIds")).containsExactly(buyable);
		assertThat(JsonPath.<Integer>read(group(id), "$.cheapest.price")).isEqualTo(500);

		em.flush();
		jdbc.update("UPDATE watched_item SET in_stock = FALSE WHERE id = ?", Long.parseLong(buyable));
		em.clear();
		assertThat(group(id)).containsEntry("cheapest", null);
	}

	@Test
	void validationMessagesAndStatuses() {
		String lazada = item("LAZADA", "ELECTRONICS", "100", true, "ACTIVE");
		String shopeeShirt = item("SHOPEE", "CLOTHING", "100", true, "ACTIVE");
		String shein = item("SHEIN", "CLOTHING", "100", true, "ACTIVE");
		long before = groupCount();

		assertError(post(json("   ", lazada, shopeeShirt)), HttpStatus.BAD_REQUEST, CompareGroupService.NAME_REQUIRED);
		assertError(post("{\"itemIds\":[\"" + lazada + "\",\"" + shopeeShirt + "\"]}"), HttpStatus.BAD_REQUEST,
				CompareGroupService.NAME_REQUIRED);
		assertError(post(json("x", lazada, lazada)), HttpStatus.BAD_REQUEST, CompareGroupService.TOO_FEW_ITEMS);
		assertError(post("{\"name\":\"x\"}"), HttpStatus.BAD_REQUEST, CompareGroupService.TOO_FEW_ITEMS);
		assertError(post(json("x", lazada, "999999999")), HttpStatus.NOT_FOUND, "Item 999999999 not found.");
		assertError(post(json("x", "abc", lazada)), HttpStatus.NOT_FOUND, "Item abc not found.");
		assertError(post(json("x", shein, shopeeShirt, lazada)), HttpStatus.BAD_REQUEST, CompareGroupService.SHEIN_CLOTHING_ONLY);
		assertThat(groupCount()).isEqualTo(before);

		ok(post(json("Shirts", shein, shopeeShirt))); // Shein with clothing only is fine
		ok(post(json("Mixed", lazada, shopeeShirt))); // the clothing rule is about Shein only
	}

	@Test
	void updateReplacesNameAndMembersAndDeleteRemovesTheGroup() {
		String a = item("LAZADA", "OTHER", "300", true, "ACTIVE");
		String b = item("SHOPEE", "OTHER", "200", true, "ACTIVE");
		String c = item("SHOPEE", "OTHER", "100", true, "ACTIVE");
		String id = JsonPath.read(ok(post(json("Old", a, b))), "$.id");

		String updated = ok(put(id, json(" New ", c, a)));
		assertThat(JsonPath.<String>read(updated, "$.id")).isEqualTo(id);
		assertThat(JsonPath.<String>read(updated, "$.name")).isEqualTo("New");
		assertThat(JsonPath.<List<String>>read(updated, "$.itemIds")).containsExactly(c, a);
		assertThat(JsonPath.<List<String>>read(updated, "$.cheapest.itemIds")).containsExactly(c);
		em.flush();
		em.clear();
		assertThat(group(id)).isEqualTo(JsonPath.read(updated, "$"));

		assertError(put(id, json("x", a)), HttpStatus.BAD_REQUEST, CompareGroupService.TOO_FEW_ITEMS);
		assertError(put("999999999", json("", a)), HttpStatus.NOT_FOUND, "Compare group 999999999 not found."); // 404 first
		assertError(put("nope", json("x", a, b)), HttpStatus.NOT_FOUND, "Compare group nope not found.");

		assertThat(mvc.delete().uri("/api/compare-groups/{id}", id)).hasStatus(HttpStatus.NO_CONTENT).body().isEmpty();
		assertError(mvc.delete().uri("/api/compare-groups/{id}", id), HttpStatus.NOT_FOUND, "Compare group " + id + " not found.");
		em.flush();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM compare_group_item WHERE group_id = ?", Long.class,
				Long.parseLong(id))).isZero();
	}

	@Test
	void deletingAnItemUnlinksItAndKeepsTheSmallerGroup() {
		String a = item("LAZADA", "OTHER", "300", true, "ACTIVE");
		String b = item("SHOPEE", "OTHER", "200", true, "ACTIVE");
		String id = JsonPath.read(ok(post(json("Pair", a, b))), "$.id");

		assertThat(mvc.delete().uri("/api/items/{id}", b)).hasStatus(HttpStatus.NO_CONTENT);
		em.flush();
		em.clear();
		Map<String, Object> after = group(id);
		assertThat(JsonPath.<List<String>>read(after, "$.itemIds")).containsExactly(a);
		assertThat(JsonPath.<List<String>>read(after, "$.cheapest.itemIds")).containsExactly(a);
	}

	// helpers

	/** Inserts an item directly (no scrape) and returns its API id. */
	private String item(String platform, String category, String price, boolean inStock, String status) {
		Long id = jdbc.queryForObject("""
						INSERT INTO watched_item (platform, url, title, category, current_price, in_stock, listing_status)
						VALUES (?, 'https://test/' || gen_random_uuid(), 'Test', ?, CAST(? AS NUMERIC), ?, ?) RETURNING id""",
				Long.class, platform, category, price, inStock, status);
		return String.valueOf(id);
	}

	/** The group as listed by GET /api/compare-groups (parsed JSON). */
	private Map<String, Object> group(String id) {
		List<Map<String, Object>> matches = JsonPath.read(ok(mvc.get().uri("/api/compare-groups")), "$[?(@.id == '" + id + "')]");
		assertThat(matches).hasSize(1);
		return matches.get(0);
	}

	private long groupCount() {
		em.flush();
		return jdbc.queryForObject("SELECT count(*) FROM compare_group", Long.class);
	}

	private static String json(String name, String... ids) {
		return "{\"name\":\"" + name + "\",\"itemIds\":[" + String.join(",", Arrays.stream(ids)
				.map(i -> "\"" + i + "\"").toList()) + "]}";
	}

	private MockMvcTester.MockMvcRequestBuilder post(String json) {
		return mvc.post().uri("/api/compare-groups").contentType(MediaType.APPLICATION_JSON).content(json);
	}

	private MockMvcTester.MockMvcRequestBuilder put(String id, String json) {
		return mvc.put().uri("/api/compare-groups/{id}", id).contentType(MediaType.APPLICATION_JSON).content(json);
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
