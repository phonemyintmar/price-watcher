package com.pm.price_watcher.deal;

import com.jayway.jsonpath.JsonPath;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.persistence.PriceObservationEntity;
import com.pm.price_watcher.persistence.PriceObservationRepository;
import com.pm.price_watcher.scrape.ProductScraper;
import com.pm.price_watcher.scrape.ScrapeResult;
import org.jspecify.annotations.Nullable;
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

/** Deal endpoints end to end against the local db (scraper mocked). Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class DealApiTests {

	@Autowired MockMvcTester mvc;
	@Autowired PriceObservationRepository observations;
	@MockitoBean ProductScraper scraper;

	@Test
	void itemDealUsesTheStoredHistory() {
		String id = addItem("https://www.lazada.co.th/products/deal-a-i1.html", "850", "1000");
		Instant now = Instant.now();
		for (int day = 1; day <= 20; day++) {
			observe(id, now.minus(Duration.ofDays(day)), "1000", true);
		}
		observe(id, now.minus(Duration.ofDays(3)).plusSeconds(60), null, true); // no-price checks are not history
		observe(id, now.minus(Duration.ofDays(40)), "700", true);

		String body = ok(mvc.get().uri("/api/items/{id}/deal", id));
		assertThat(JsonPath.<String>read(body, "$.itemId")).isEqualTo(id);
		assertThat(JsonPath.<String>read(body, "$.verdict")).isEqualTo("REAL_DEAL");
		assertThat(JsonPath.<String>read(body, "$.explanation")).isEqualTo("฿850 is 15% below the 30-day median of ฿1,000.");
		assertThat(body).contains("\"currentPrice\":850,", "\"median30d\":1000,", "\"percentVsMedian\":-15,",
				"\"advertisedDiscountPercent\":15,");
		assertThat(JsonPath.<Integer>read(body, "$.low30d.price")).isEqualTo(850);
		assertThat(JsonPath.<Integer>read(body, "$.allTimeLow.price")).isEqualTo(700);
		assertThat(JsonPath.<String>read(body, "$.allTimeLow.timestamp")).endsWith("Z");
	}

	@Test
	void dealsHasOneAssessmentPerItem() {
		String a = addItem("https://www.lazada.co.th/products/deal-a-i1.html", "100", null);
		String b = addItem("https://shopee.co.th/deal-b-i.1.2", "200", null);

		String body = ok(mvc.get().uri("/api/deals"));
		assertThat(JsonPath.<List<String>>read(body, "$[*].itemId")).contains(a, b).doesNotHaveDuplicates();
		String one = ok(mvc.get().uri("/api/items/{id}/deal", b));
		assertThat(JsonPath.<String>read(one, "$.verdict")).isEqualTo("INSUFFICIENT_DATA");
		assertThat(JsonPath.<String>read(one, "$.explanation"))
				.isEqualTo("Only 1 day(s) of price history in the last 30 days; need 7 to judge.");
		assertThat(one).contains("\"advertisedDiscountPercent\":null", "\"median30d\":200,");
		assertThat(JsonPath.<List<String>>read(body, "$[?(@.itemId == '" + b + "')].explanation"))
				.containsExactly(JsonPath.<String>read(one, "$.explanation"));
	}

	@Test
	void unknownItemIs404() {
		assertThat(mvc.get().uri("/api/items/{id}/deal", "999999999")).hasStatus(HttpStatus.NOT_FOUND)
				.bodyJson().extractingPath("$.detail").isEqualTo("Item 999999999 not found.");
	}

	// helpers

	private String addItem(String url, String price, @Nullable String original) {
		given(scraper.scrape(any(Platform.class), anyString(), any())).willReturn(new ScrapeResult(false, "Test", null, null,
				ItemCategory.OTHER, new BigDecimal(price), original == null ? null : new BigDecimal(original), true, List.of()));
		return JsonPath.read(ok(mvc.post().uri("/api/items").contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\":\"" + url + "\"}")), "$.id");
	}

	private void observe(String itemId, Instant at, @Nullable String price, boolean inStock) {
		PriceObservationEntity o = new PriceObservationEntity();
		o.setItemId(Long.parseLong(itemId));
		o.setObservedAt(at);
		o.setPrice(price == null ? null : new BigDecimal(price));
		o.setInStock(inStock);
		observations.save(o);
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
