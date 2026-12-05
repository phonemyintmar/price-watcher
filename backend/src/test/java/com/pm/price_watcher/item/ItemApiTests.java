package com.pm.price_watcher.item;

import com.jayway.jsonpath.JsonPath;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.persistence.PriceObservationEntity;
import com.pm.price_watcher.persistence.PriceObservationRepository;
import com.pm.price_watcher.persistence.WatchedItemRepository;
import com.pm.price_watcher.scrape.ProductScraper;
import com.pm.price_watcher.scrape.ScrapeException;
import com.pm.price_watcher.scrape.ScrapeResult;
import com.pm.price_watcher.scrape.ShortLinkException;
import com.pm.price_watcher.scrape.ShortLinkResolver;
import jakarta.persistence.EntityManager;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

/**
 * Item endpoints end to end (controller, services, real local db) with the scraper and short-link resolver mocked.
 * Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
@RecordApplicationEvents
class ItemApiTests {

	private static final String LAZADA = "https://www.lazada.co.th/products/test-airpods-i123.html";
	private static final String SHEIN = "https://th.shein.com/test-tee-p-1.html";
	private static final String ISO_INSTANT = "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z";

	@Autowired MockMvcTester mvc;
	@Autowired PriceObservationRepository observations;
	@Autowired JdbcTemplate jdbc;
	@Autowired EntityManager em;
	@Autowired ApplicationEvents events;
	@MockitoBean ProductScraper scraper;
	@MockitoBean ShortLinkResolver shortLinks;
	@MockitoSpyBean WatchedItemRepository items;

	@BeforeEach
	void scraperFindsAPrice() {
		scrapeReturns(found(new BigDecimal("1290.50")));
	}

	@Test
	void addReturnsTheFullItemInWireFormat() {
		String body = ok(add("{\"url\":\"" + LAZADA + "?spm=abc\",\"targetPrice\":1200}"));

		assertThat(JsonPath.<Object>read(body, "$.id")).isInstanceOf(String.class);
		assertThat(JsonPath.<String>read(body, "$.platform")).isEqualTo("LAZADA");
		assertThat(JsonPath.<String>read(body, "$.url")).isEqualTo(LAZADA);
		assertThat(JsonPath.<String>read(body, "$.category")).isEqualTo("OTHER");
		assertThat(JsonPath.<String>read(body, "$.listingStatus")).isEqualTo("ACTIVE");
		assertThat(JsonPath.<Double>read(body, "$.currentPrice")).isEqualTo(1290.5);
		assertThat(JsonPath.<Number>read(body, "$.targetPrice").doubleValue()).isEqualTo(1200);
		assertThat(JsonPath.<String>read(body, "$.notes")).isEmpty();
		String createdAt = JsonPath.read(body, "$.createdAt");
		assertThat(createdAt).matches(ISO_INSTANT);
		assertThat(JsonPath.<String>read(body, "$.lastCheckedAt")).isEqualTo(createdAt);
		assertThat(JsonPath.<String>read(body, "$.lastSuccessAt")).isEqualTo(createdAt);
		// nullable fields are present as null, never omitted
		for (String field : List.of("imageUrl", "variant", "originalPrice", "lastError", "snoozedUntil")) {
			assertThat(body).contains("\"" + field + "\":null");
		}
		assertThat(body).contains("\"muted\":false", "\"removalDismissed\":false", "\"inStock\":true", "\"targetPrice\":1200,", "\"currentPrice\":1290.5,");

		String id = JsonPath.read(body, "$.id");
		assertThat(ok(mvc.get().uri("/api/items/{id}/history", id))).contains("\"price\":1290.5");
		assertThat(jdbc.queryForList("SELECT kind || ':' || enabled || ':' || COALESCE(percent::text, '-') FROM alert_rule "
				+ "WHERE item_id = ? ORDER BY position", String.class, Long.parseLong(id)))
				.containsExactly("AT_OR_BELOW_TARGET:true:-", "PERCENT_DROP:false:10", "ALL_TIME_LOW:true:-",
						"BACK_IN_STOCK:true:-", "PRICE_INCREASE:false:-");

		ItemCheckedEvent event = events.stream(ItemCheckedEvent.class).findFirst().orElseThrow();
		assertThat(event.previous()).isNull();
		assertThat(event.current().price()).isEqualByComparingTo("1290.50");
	}

	@Test
	void addValidatesInput() {
		assertError(add("{\"url\":\"https://example.com/x\"}"), HttpStatus.BAD_REQUEST,
				"Only Lazada, Shopee and Shein Thailand product links are supported.");
		assertError(add("{}"), HttpStatus.BAD_REQUEST, "Only Lazada, Shopee and Shein Thailand product links are supported.");
		assertError(add("{\"url\":\"" + LAZADA + "\",\"targetPrice\":0}"), HttpStatus.BAD_REQUEST,
				"Target price must be a positive amount in baht.");
		assertError(add("{\"url\":\"" + LAZADA + "\",\"targetPrice\":-5}"), HttpStatus.BAD_REQUEST,
				"Target price must be a positive amount in baht.");

		scrapeReturns(sheinPage());
		assertError(add("{\"url\":\"" + SHEIN + "\"}"), HttpStatus.BAD_REQUEST, "Pick a size: XS, S, M, L, XL.");
		assertError(add("{\"url\":\"" + SHEIN + "\",\"variant\":\"XXL\"}"), HttpStatus.BAD_REQUEST, "Pick a size: XS, S, M, L, XL.");
		String shein = ok(add("{\"url\":\"" + SHEIN + "\",\"variant\":\" M \"}"));
		assertThat(JsonPath.<String>read(shein, "$.variant")).isEqualTo("M");
		assertThat(JsonPath.<String>read(shein, "$.category")).isEqualTo("CLOTHING");
		assertError(add("{\"url\":\"" + SHEIN + "?x=1\",\"variant\":\"M\"}"), HttpStatus.CONFLICT, "You are already watching this item.");
		assertThat(add("{\"url\":\"" + SHEIN + "\",\"variant\":\"L\"}")).hasStatusOk();
	}

	@Test
	void duplicateWithoutVariantIsAConflict() {
		ok(add("{\"url\":\"" + LAZADA + "\"}"));
		assertError(add("{\"url\":\"www.lazada.co.th/products/test-airpods-i123.html\"}"),
				HttpStatus.CONFLICT, "You are already watching this item.");
	}

	@Test
	void previewResolvesShortLinksAndSavesNothing() {
		given(shortLinks.resolve(URI.create("https://shp.ee/abc"))).willReturn(URI.create("https://shopee.co.th/test-item-i.1.2?x=1"));
		String body = ok(mvc.post().uri("/api/items/preview").contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"shp.ee/abc\"}"));

		assertThat(JsonPath.<String>read(body, "$.url")).isEqualTo("https://shopee.co.th/test-item-i.1.2");
		assertThat(JsonPath.<String>read(body, "$.platform")).isEqualTo("SHOPEE");
		assertThat(JsonPath.<Boolean>read(body, "$.variantRequired")).isFalse();
		assertThat(body).contains("\"variantOptions\":[]", "\"imageUrl\":null");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM watched_item WHERE url LIKE '%test-item-i.1.2'", Long.class)).isZero();

		given(shortLinks.resolve(URI.create("https://shp.ee/bad"))).willThrow(new ShortLinkException("timeout"));
		assertError(mvc.post().uri("/api/items/preview").contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://shp.ee/bad\"}"),
				HttpStatus.BAD_REQUEST, "Could not open that short link. Paste the full product link instead.");
		assertError(mvc.post().uri("/api/items/preview").contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"lazada.co.th.evil.com/x\"}"),
				HttpStatus.BAD_REQUEST, "Only Lazada, Shopee and Shein Thailand product links are supported.");
	}

	@Test
	void shortLinkThatDoesNotRedirectIsRejectedNotSaved() {
		URI shortLink = URI.create("https://s.lazada.co.th/s.abc");
		given(shortLinks.resolve(shortLink)).willReturn(shortLink); // lands on a JS/app-link page, no HTTP redirect
		assertError(add("{\"url\":\"" + shortLink + "\"}"), HttpStatus.BAD_REQUEST,
				"Could not open that short link. Paste the full product link instead.");
		assertError(mvc.post().uri("/api/items/preview").contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"" + shortLink + "\"}"),
				HttpStatus.BAD_REQUEST, "Could not open that short link. Paste the full product link instead.");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM watched_item WHERE url LIKE '%s.lazada.co.th%'", Long.class)).isZero();
	}

	@Test
	void duplicateAddRaceIsAConflictNotAServerError() {
		ok(add("{\"url\":\"" + LAZADA + "\"}"));
		given(items.isWatched(anyString(), anyString())).willReturn(false); // the other add slipped past the pre-check
		assertError(add("{\"url\":\"" + LAZADA + "\"}"), HttpStatus.CONFLICT, "You are already watching this item.");
	}

	@Test
	void unknownIdsAre404() {
		assertError(mvc.get().uri("/api/items/999999999"), HttpStatus.NOT_FOUND, "Item 999999999 not found.");
		assertError(mvc.get().uri("/api/items/item-1/health"), HttpStatus.NOT_FOUND, "Item item-1 not found.");
		assertError(mvc.delete().uri("/api/items/999999999"), HttpStatus.NOT_FOUND, "Item 999999999 not found.");
		assertError(mvc.post().uri("/api/items/999999999/check"), HttpStatus.NOT_FOUND, "Item 999999999 not found.");
	}

	@Test
	void patchTellsAbsentFromNull() {
		String id = addItem("{\"url\":\"" + LAZADA + "\",\"targetPrice\":1000,\"notes\":\"for mum\"}");

		String notesOnly = ok(patch(id, "{\"notes\":\"wait for 12.12\"}"));
		assertThat(JsonPath.<Number>read(notesOnly, "$.targetPrice").doubleValue()).isEqualTo(1000);
		assertThat(JsonPath.<String>read(notesOnly, "$.notes")).isEqualTo("wait for 12.12");

		String cleared = ok(patch(id, "{\"targetPrice\":null}"));
		assertThat(cleared).contains("\"targetPrice\":null");
		assertThat(JsonPath.<String>read(cleared, "$.notes")).isEqualTo("wait for 12.12");

		assertThat(JsonPath.<Double>read(ok(patch(id, "{\"targetPrice\":899.5}")), "$.targetPrice")).isEqualTo(899.5);
		assertError(patch(id, "{\"targetPrice\":0}"), HttpStatus.BAD_REQUEST, "Target price must be a positive amount in baht.");
	}

	@Test
	void deleteCascadesToChildRows() {
		String id = addItem("{\"url\":\"" + LAZADA + "\"}");
		String other = addItem("{\"url\":\"" + LAZADA.replace("i123", "i456") + "\"}");
		long groupId = jdbc.queryForObject("INSERT INTO compare_group (name) VALUES ('test') RETURNING id", Long.class);
		em.flush();
		jdbc.update("INSERT INTO compare_group_item (group_id, item_id, position) VALUES (?, ?, 0), (?, ?, 1)",
				groupId, Long.parseLong(id), groupId, Long.parseLong(other));

		assertThat(mvc.delete().uri("/api/items/{id}", id)).hasStatus(HttpStatus.NO_CONTENT).body().isEmpty();
		em.flush();
		for (String table : List.of("watched_item WHERE id", "price_observation WHERE item_id", "alert_rule WHERE item_id",
				"item_alert_state WHERE item_id", "compare_group_item WHERE item_id")) {
			assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " = ?", Long.class, Long.parseLong(id))).as(table).isZero();
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM compare_group_item WHERE group_id = ?", Long.class, groupId)).isOne();
		assertError(mvc.get().uri("/api/items/{id}", id), HttpStatus.NOT_FOUND, "Item " + id + " not found.");
	}

	@Test
	void historyIsAscendingInclusiveAndSkipsNoPriceChecks() {
		String id = addItem("{\"url\":\"" + LAZADA + "\"}");
		long itemId = Long.parseLong(id);
		observe(itemId, "2026-11-03T00:00:00Z", "900", false);
		observe(itemId, "2026-11-01T00:00:00Z", "1000", true);
		observe(itemId, "2026-11-02T00:00:00Z", null, true);
		observe(itemId, "2026-10-31T23:59:59Z", "1100", true);

		String body = ok(mvc.get().uri("/api/items/{id}/history?from=2026-11-01T00:00:00.000Z&to=2026-11-03T00:00:00Z", id));
		assertThat(JsonPath.<List<String>>read(body, "$[*].timestamp"))
				.containsExactly("2026-11-01T00:00:00Z", "2026-11-03T00:00:00Z");
		assertThat(JsonPath.<List<Boolean>>read(body, "$[*].inStock")).containsExactly(true, false);
		assertThat(JsonPath.<List<Object>>read(ok(mvc.get().uri("/api/items/{id}/history", id)), "$")).hasSize(4);
		assertError(mvc.get().uri("/api/items/{id}/history?from=yesterday", id), HttpStatus.BAD_REQUEST,
				"Invalid value 'yesterday' for from.");
	}

	@Test
	void twoNoPriceChecksInARowMarkTheParserBrokenUntilAPriceIsFoundAgain() {
		String id = addItem("{\"url\":\"" + LAZADA + "\"}");

		scrapeReturns(found(null));
		String first = ok(mvc.post().uri("/api/items/{id}/check", id));
		assertThat(JsonPath.<String>read(first, "$.status")).isEqualTo("OK");
		assertThat(JsonPath.<String>read(first, "$.item.listingStatus")).isEqualTo("ACTIVE");
		assertThat(JsonPath.<String>read(first, "$.item.lastError")).isEqualTo("Price element not found on page.");
		assertThat(JsonPath.<Number>read(first, "$.item.currentPrice").doubleValue()).isEqualTo(1290.5); // last known price kept

		String second = ok(mvc.post().uri("/api/items/{id}/check", id));
		assertThat(JsonPath.<String>read(second, "$.status")).isEqualTo("PARSER_BROKEN");
		assertThat(JsonPath.<List<String>>read(second, "$.reasons")).containsExactly("Page could not be read: Price element not found on page.");
		assertThat(JsonPath.<String>read(ok(mvc.get().uri("/api/items/{id}/health", id)), "$.status")).isEqualTo("PARSER_BROKEN");

		scrapeReturns(found(new BigDecimal("999")));
		String recovered = ok(mvc.post().uri("/api/items/{id}/check", id));
		assertThat(JsonPath.<String>read(recovered, "$.status")).isEqualTo("OK");
		assertThat(recovered).contains("\"lastError\":null", "\"currentPrice\":999,");
		em.flush();

		List<ItemCheckedEvent> checks = events.stream(ItemCheckedEvent.class).toList();
		assertThat(checks).hasSize(4); // add + 3 checks
		assertThat(checks.get(3).previous().price()).isNull();
		assertThat(checks.get(3).current().price()).isEqualByComparingTo("999");
		assertThat(jdbc.queryForObject("SELECT consecutive_no_price FROM item_alert_state WHERE item_id = ?", Integer.class,
				Long.parseLong(id))).isZero();
	}

	@Test
	void removedListingIsDeadAndCanBeKept() {
		String id = addItem("{\"url\":\"" + LAZADA + "\"}");
		assertError(mvc.post().uri("/api/items/{id}/keep", id), HttpStatus.CONFLICT, "Only removed listings can be kept.");

		scrapeReturns(ScrapeResult.removed());
		String dead = ok(mvc.post().uri("/api/items/{id}/check", id));
		assertThat(JsonPath.<String>read(dead, "$.status")).isEqualTo("DEAD_LISTING");
		assertThat(JsonPath.<List<String>>read(dead, "$.reasons"))
				.containsExactly("Listing was removed or is no longer available. Last known price ฿1,290.5.");
		assertThat(JsonPath.<String>read(dead, "$.item.lastError")).isEqualTo("Listing not found (404).");

		assertThat(JsonPath.<Boolean>read(ok(mvc.post().uri("/api/items/{id}/keep", id)), "$.removalDismissed")).isTrue();
	}

	@Test
	void removedListingStaysRemovedUntilAPriceIsFound() {
		String id = addItem("{\"url\":\"" + LAZADA + "\"}");
		scrapeReturns(ScrapeResult.removed());
		ok(mvc.post().uri("/api/items/{id}/check", id));
		ok(mvc.post().uri("/api/items/{id}/keep", id));

		scrapeReturns(found(null));
		for (int i = 0; i < 2; i++) { // even a no-price streak does not turn it into ACTIVE or PARSER_BROKEN
			String noPrice = ok(mvc.post().uri("/api/items/{id}/check", id));
			assertThat(JsonPath.<String>read(noPrice, "$.item.listingStatus")).isEqualTo("REMOVED");
			assertThat(JsonPath.<String>read(noPrice, "$.status")).isEqualTo("DEAD_LISTING");
			assertThat(JsonPath.<Boolean>read(noPrice, "$.item.removalDismissed")).isTrue();
		}

		scrapeReturns(found(new BigDecimal("999")));
		String back = ok(mvc.post().uri("/api/items/{id}/check", id));
		assertThat(JsonPath.<String>read(back, "$.item.listingStatus")).isEqualTo("ACTIVE");
		assertThat(JsonPath.<Boolean>read(back, "$.item.removalDismissed")).isFalse();
		assertThat(back).contains("\"lastError\":null", "\"currentPrice\":999,");
	}

	@Test
	void unreachablePageIsRecordedNotThrown() {
		String id = addItem("{\"url\":\"" + LAZADA + "\"}");
		given(scraper.scrape(any(), anyString(), any())).willThrow(new ScrapeException("Timed out loading the page.", null));

		String body = ok(mvc.post().uri("/api/items/{id}/check", id));
		assertThat(JsonPath.<String>read(body, "$.item.lastError")).isEqualTo("Timed out loading the page.");
		assertThat(JsonPath.<String>read(body, "$.item.listingStatus")).isEqualTo("ACTIVE");
	}

	@Test
	void healthListsEveryItemAndFlagsStaleOnes() {
		String fresh = addItem("{\"url\":\"" + LAZADA + "\"}");
		String stale = addItem("{\"url\":\"" + LAZADA.replace("i123", "i789") + "\"}");
		em.flush();
		jdbc.update("UPDATE watched_item SET last_success_at = now() - interval '11 hours' WHERE id = ?", Long.parseLong(stale));
		em.clear();

		String body = ok(mvc.get().uri("/api/health"));
		assertThat(JsonPath.<List<String>>read(body, "$[?(@.item.id == '" + fresh + "')].status")).containsExactly("OK");
		assertThat(JsonPath.<List<String>>read(body, "$[?(@.item.id == '" + stale + "')].status")).containsExactly("STALE");
		assertThat(JsonPath.<List<String>>read(body, "$[?(@.item.id == '" + stale + "')].reasons[0]"))
				.containsExactly("Last successful check was 11h ago (expected every 5h).");

		String checked = ok(mvc.post().uri("/api/items/check"));
		assertThat(JsonPath.<List<String>>read(checked, "$[?(@.item.id == '" + stale + "')].status")).containsExactly("OK");
	}

	// helpers

	private MockMvcTester.MockMvcRequestBuilder add(String json) {
		return mvc.post().uri("/api/items").contentType(MediaType.APPLICATION_JSON).content(json);
	}

	private MockMvcTester.MockMvcRequestBuilder patch(String id, String json) {
		return mvc.patch().uri("/api/items/{id}", id).contentType(MediaType.APPLICATION_JSON).content(json);
	}

	private String addItem(String json) {
		return JsonPath.read(ok(add(json)), "$.id");
	}

	private static String ok(MockMvcTester.MockMvcRequestBuilder request) {
		MvcTestResult result = request.exchange();
		assertThat(result).hasStatusOk();
		try {
			return result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
		} catch (java.io.UnsupportedEncodingException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void assertError(MockMvcTester.MockMvcRequestBuilder request, HttpStatus status, String detail) {
		assertThat(request).hasStatus(status).bodyJson().extractingPath("$.detail").isEqualTo(detail);
	}

	private void scrapeReturns(ScrapeResult result) {
		given(scraper.scrape(any(Platform.class), anyString(), any())).willReturn(result);
	}

	private void observe(long itemId, String at, @Nullable String price, boolean inStock) {
		PriceObservationEntity o = new PriceObservationEntity();
		o.setItemId(itemId);
		o.setObservedAt(Instant.parse(at));
		o.setPrice(price == null ? null : new BigDecimal(price));
		o.setInStock(inStock);
		observations.save(o);
	}

	private static ScrapeResult found(@Nullable BigDecimal price) {
		return new ScrapeResult(false, "Test AirPods", null, "Test Shop", ItemCategory.OTHER, price, null, true, List.of());
	}

	private static ScrapeResult sheinPage() {
		return new ScrapeResult(false, "Test Tee", null, "SHEIN", ItemCategory.OTHER, new BigDecimal("259"), null, true,
				List.of("XS", "S", "M", "L", "XL"));
	}
}
