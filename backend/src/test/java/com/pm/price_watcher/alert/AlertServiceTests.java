package com.pm.price_watcher.alert;

import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.item.ItemCheckService;
import com.pm.price_watcher.item.ItemService;
import com.pm.price_watcher.item.NewItem;
import com.pm.price_watcher.schedule.SchedulingConfig;
import com.pm.price_watcher.scrape.ProductScraper;
import com.pm.price_watcher.scrape.ScrapeResult;
import com.pm.price_watcher.scrape.ShortLinkResolver;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * The alert engine wired to the real check pipeline and db: state committed with the check, messages sent only after
 * commit, notifier failures harmless. Not transactional (after-commit sending needs real commits), so every test
 * deletes its items afterwards.
 */
@SpringBootTest
@ActiveProfiles("local")
class AlertServiceTests {

	private static final String URL = "https://www.lazada.co.th/products/u5-alert-test-i1.html";

	@Autowired ItemService items;
	@Autowired ItemCheckService checks;
	@Autowired DailySummaryService summary;
	@Autowired JdbcTemplate jdbc;
	@Autowired TransactionTemplate tx;
	@Autowired ApplicationContext context;
	@MockitoBean ProductScraper scraper;
	@MockitoBean ShortLinkResolver shortLinks;
	@MockitoBean Notifier notifier;

	@AfterEach
	void deleteTestItems() {
		jdbc.update("DELETE FROM watched_item WHERE url = ?", URL);
	}

	@Test
	void firstCheckCanHitTheTargetButNeverAllTimeLowThenTransitionsFireOnce() {
		scrape("950");
		long id = add("1000");
		assertThat(sent()).containsExactly("""
				Target price reached
				#%d Test AirPods (Lazada)
				Price: ฿950 (target ฿1,000)
				%s""".formatted(id, URL));

		scrape("900");
		checks.check(id);
		assertThat(sent()).last().asString().startsWith("New all-time low\n").contains("฿950 → ฿900");

		checks.check(id); // same price: nothing new
		verify(notifier, times(2)).send(anyString());
		assertThat(state(id)).containsEntry("target_condition_active", true)
				.containsEntry("last_alerted_all_time_low", new BigDecimal("900.00"))
				.containsEntry("last_observed_price", new BigDecimal("900.00"));
	}

	@Test
	void scraperBrokenOncePerStreakAndNotSilencedByMute() {
		scrape("950");
		long id = add(null);
		items.mute(String.valueOf(id));
		scrape(null);
		checks.check(id);
		verify(notifier, never()).send(anyString());
		checks.check(id);
		checks.check(id);
		assertThat(sent()).singleElement().asString().startsWith("Can't read the price");
		assertThat(state(id)).containsEntry("scraper_broken_alerted", true).containsEntry("consecutive_no_price", 3);

		scrape("1");
		checks.check(id); // muted: the big drop / new low is not sent
		verify(notifier, times(1)).send(anyString());
		assertThat(state(id)).containsEntry("scraper_broken_alerted", false);
	}

	@Test
	void notifierFailureDoesNotBreakTheCheck() {
		willThrow(new IllegalStateException("Telegram down")).given(notifier).send(anyString());
		scrape("950");
		long id = add("1000"); // target alert fails to send: the add still succeeds
		scrape("800");
		assertThat(checks.check(id).currentPrice()).isEqualByComparingTo("800");
		verify(notifier, times(2)).send(anyString());
		assertThat(state(id)).containsEntry("last_observed_price", new BigDecimal("800.00"));
	}

	@Test
	void rolledBackCheckSendsNothingAndKeepsTheState() {
		scrape("950");
		long id = add(null);
		scrape("500");
		tx.executeWithoutResult(status -> {
			checks.check(id);
			status.setRollbackOnly();
		});
		verify(notifier, never()).send(anyString());
		assertThat(state(id)).containsEntry("last_observed_price", new BigDecimal("950.00"));
	}

	@Test
	void dailySummaryIsSentThroughTheNotifier() {
		scrape("950");
		long id = add("900");
		summary.send();
		assertThat(sent()).singleElement().asString().startsWith("Daily summary, ")
				.contains("#" + id + " Test AirPods (Lazada)\nnow ฿950 · lowest ฿950 · target ฿900");
	}

	@Test
	void noBackgroundJobsInTests() {
		assertThat(context.getBeanNamesForType(SchedulingConfig.class)).isEmpty();
	}

	private long add(@Nullable String target) {
		return Long.parseLong(items.add(new NewItem(URL, null, target == null ? null : new BigDecimal(target), null)).id());
	}

	private void scrape(@Nullable String price) {
		given(scraper.scrape(any(Platform.class), anyString(), any())).willReturn(new ScrapeResult(false, "Test AirPods",
				null, "Test Shop", ItemCategory.OTHER, price == null ? null : new BigDecimal(price), null, true, List.of()));
	}

	private List<String> sent() {
		ArgumentCaptor<String> texts = ArgumentCaptor.forClass(String.class);
		verify(notifier, org.mockito.Mockito.atLeast(0)).send(texts.capture());
		return texts.getAllValues();
	}

	private Map<String, Object> state(long id) {
		return jdbc.queryForMap("SELECT * FROM item_alert_state WHERE item_id = ?", id);
	}
}
