package com.pm.price_watcher.telegram;

import com.pm.price_watcher.alert.LoggingNotifier;
import com.pm.price_watcher.alert.Notifier;
import com.pm.price_watcher.config.PriceWatcherProperties;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.item.ItemService;
import com.pm.price_watcher.item.ItemUpdate;
import com.pm.price_watcher.scrape.ProductScraper;
import com.pm.price_watcher.scrape.ScrapeResult;
import com.pm.price_watcher.scrape.ShortLinkException;
import com.pm.price_watcher.scrape.ShortLinkResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URI;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.pm.price_watcher.telegram.BotCommandHandlerImpl.ADD_USAGE;
import static com.pm.price_watcher.telegram.BotCommandHandlerImpl.HELP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * Every bot command through the real ItemService and local db (scraper and short-link resolver mocked). The
 * watchlist is emptied inside each test's transaction, which rolls back.
 */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class BotCommandHandlerTests {

	private static final String LAZADA = "https://www.lazada.co.th/products/test-airpods-i123.html";
	private static final String SHEIN = "https://th.shein.com/test-tee-p-1.html";
	private static final Pattern ADDED_ID = Pattern.compile("^Now watching #(\\d+) ");

	@Autowired BotCommandHandler bot;
	@Autowired ItemService items;
	@Autowired JdbcTemplate jdbc;
	@Autowired ApplicationContext context;
	@MockitoBean ProductScraper scraper;
	@MockitoBean ShortLinkResolver shortLinks;

	@BeforeEach
	void emptyWatchlistAndScraperFindsAPrice() {
		jdbc.update("DELETE FROM watched_item");
		scrapeReturns(lazadaPage());
	}

	@Test
	void botIsOffInTestsSoAlertsAreOnlyLogged() {
		assertThat(context.getBean(Notifier.class)).isInstanceOf(LoggingNotifier.class);
		assertThat(context.getBeanNamesForType(TelegramPoller.class)).isEmpty();
		assertThat(context.getBeanNamesForType(TelegramClient.class)).isEmpty();
	}

	@Test
	void helpStartAndUnknownCommands() {
		assertThat(bot.handle("/start")).isEqualTo(HELP);
		assertThat(bot.handle(" /HELP@PriceWatchBot ")).isEqualTo(HELP);
		assertThat(bot.handle("/foo 1")).isEqualTo("Unknown command.\n\n" + HELP);
		assertThat(bot.handle("hello there")).isEqualTo("Unknown command.\n\n" + HELP);
		assertThat(bot.handle("")).isEqualTo("Unknown command.\n\n" + HELP);
	}

	@Test
	void addSavesTheItemWithTargetAndReplies() {
		String reply = bot.handle("/add " + LAZADA + "?spm=x ฿1,200");

		String id = id(reply);
		assertThat(reply).isEqualTo("Now watching #" + id + " Test AirPods (Lazada)\nPrice: ฿1,290.5 (target ฿1,200)");
		assertThat(items.get(id).url()).isEqualTo(LAZADA);
		assertThat(items.get(id).targetPrice()).isEqualByComparingTo("1200");
		assertThat(items.history(id, null, null)).hasSize(1);
	}

	@Test
	void addResolvesShortLinks() {
		given(shortLinks.resolve(URI.create("https://shp.ee/abc"))).willReturn(URI.create("https://shopee.co.th/test-item-i.1.2?x=1"));

		String reply = bot.handle("/add https://shp.ee/abc");

		assertThat(reply).matches("Now watching #\\d+ Test AirPods \\(Shopee\\)\nPrice: ฿1,290.5 \\(no target\\)");
		assertThat(items.get(id(reply)).url()).isEqualTo("https://shopee.co.th/test-item-i.1.2");
	}

	@Test
	void addSheinNeedsASize() {
		scrapeReturns(sheinPage());

		assertThat(bot.handle("/add " + SHEIN)).isEqualTo("Pick a size: XS, S, M, L, XL.\n" + ADD_USAGE);
		assertThat(bot.handle("/add " + SHEIN + " size=XXL")).isEqualTo("Pick a size: XS, S, M, L, XL.\n" + ADD_USAGE);
		String reply = bot.handle("/add " + SHEIN + " SIZE=M 200");
		assertThat(reply).matches("Now watching #\\d+ Test Tee \\[M] \\(Shein\\)\nPrice: ฿259 \\(target ฿200\\)");
		assertThat(items.get(id(reply)).variant()).isEqualTo("M");
	}

	@Test
	void addErrors() {
		assertThat(bot.handle("/add")).isEqualTo(ADD_USAGE);
		assertThat(bot.handle("/add https://example.com/x"))
				.isEqualTo("Only Lazada, Shopee and Shein Thailand product links are supported.\n" + ADD_USAGE);
		assertThat(bot.handle("/add not-a-url"))
				.isEqualTo("Only Lazada, Shopee and Shein Thailand product links are supported.\n" + ADD_USAGE);
		assertThat(bot.handle("/add " + LAZADA + " cheap")).isEqualTo("Target price must be a number in baht, e.g. 1290.\n" + ADD_USAGE);
		assertThat(bot.handle("/add " + LAZADA + " 0")).isEqualTo("Target price must be a positive amount in baht.\n" + ADD_USAGE);
		assertThat(bot.handle("/add " + LAZADA + " 100 200")).isEqualTo("Too many arguments.\n" + ADD_USAGE);
		given(shortLinks.resolve(URI.create("https://s.lazada.co.th/s.bad"))).willThrow(new ShortLinkException("timeout"));
		assertThat(bot.handle("/add https://s.lazada.co.th/s.bad"))
				.isEqualTo("Could not open that short link. Paste the full product link instead.\n" + ADD_USAGE);
		assertThat(items.list()).isEmpty();

		bot.handle("/add " + LAZADA);
		assertThat(bot.handle("/add " + LAZADA)).isEqualTo("You are already watching this item.");
	}

	@Test
	void listShowsPriceLowestSeenAndTarget() {
		assertThat(bot.handle("/list")).isEqualTo("No items watched yet. Add one with /add <url>.");

		String first = id(bot.handle("/add " + LAZADA + " 1000"));
		observe(first, "2026-12-01T03:00:00Z", "990", true);
		scrapeReturns(sheinPage());
		String second = id(bot.handle("/add " + SHEIN + " size=M"));

		assertThat(bot.handle("/list")).isEqualTo("""
				2 items watched:

				#%s Test AirPods (Lazada)
				now ฿1,290.5 · lowest ฿990 · target ฿1,000

				#%s Test Tee [M] (Shein)
				now ฿259 · lowest ฿259 · no target""".formatted(first, second));
	}

	@Test
	void showGivesDetails() {
		String id = id(bot.handle("/add " + LAZADA + " 1000"));
		observe(id, "2026-12-01T03:00:00Z", "990", true);
		ItemUpdate notes = new ItemUpdate();
		notes.setNotes("for mum");
		items.update(id, notes);
		items.mute(id);

		String reply = bot.handle("/show #" + id);

		assertThat(reply).startsWith("#" + id + " Test AirPods (Lazada)\nPrice: ฿1,290.5 (was ฿1,500), in stock\n"
				+ "Lowest seen: ฿990 on 1 Dec 2026 10:00\nTarget: ฿1,000\nHealth: Healthy\nLast checked: ");
		assertThat(reply).endsWith("\nAlerts: muted\nNotes: for mum\n" + LAZADA);
		assertThat(bot.handle("/show " + id)).isEqualTo(reply);
	}

	@Test
	void idCommandsRejectMissingBadAndUnknownIds() {
		for (String command : List.of("/show", "/history", "/remove")) {
			String usage = "Usage: " + command + " <id>  (the number shown as #12 in /list)";
			assertThat(bot.handle(command)).isEqualTo(usage);
			assertThat(bot.handle(command + " abc")).isEqualTo(usage);
			assertThat(bot.handle(command + " 1 2")).isEqualTo(usage);
			assertThat(bot.handle(command + " -1")).isEqualTo(usage);
			assertThat(bot.handle(command + " 999999999")).isEqualTo("Item 999999999 not found.");
		}
	}

	@Test
	void removeStopsWatching() {
		String id = id(bot.handle("/add " + LAZADA));

		assertThat(bot.handle("/remove " + id)).isEqualTo("Stopped watching #" + id + " Test AirPods (Lazada).");
		assertThat(items.list()).isEmpty();
		assertThat(bot.handle("/remove " + id)).isEqualTo("Item " + id + " not found.");
	}

	@Test
	void historyListsRecentPricesWithSparkline() {
		String id = id(bot.handle("/add " + LAZADA));
		jdbc.update("DELETE FROM price_observation WHERE item_id = ?", Long.parseLong(id));
		assertThat(bot.handle("/history " + id)).isEqualTo("#" + id + " Test AirPods (Lazada)\nNo prices recorded yet.");

		observe(id, "2026-12-01T03:00:00Z", "1000", true);
		observe(id, "2026-12-02T03:00:00Z", "1500", false);
		observe(id, "2026-12-02T15:00:00Z", null, true); // no price: not a history point
		observe(id, "2026-12-03T03:00:00Z", "500", true);

		assertThat(bot.handle("/history " + id)).isEqualTo("""
				#%s Test AirPods (Lazada)
				Last 3 prices (Asia/Bangkok), oldest first:
				▅█▁
				low ฿500 · high ฿1,500

				1 Dec 2026 10:00  ฿1,000
				2 Dec 2026 10:00  ฿1,500 (sold out)
				3 Dec 2026 10:00  ฿500""".formatted(id));
	}

	@Test
	void historyShowsOnlyTheLatestPoints() {
		String id = id(bot.handle("/add " + LAZADA));
		for (int day = 1; day <= 25; day++) {
			observe(id, "2026-11-%02dT03:00:00Z".formatted(day), String.valueOf(100 + day), true);
		}

		String reply = bot.handle("/history " + id);

		assertThat(reply).contains("Last 20 prices", "\n7 Nov 2026 10:00  ฿107\n", "low ฿107 · high ฿1,290.5");
		assertThat(reply).doesNotContain("\n6 Nov 2026");
	}

	@Test
	void sparklineScalesBetweenLowAndHigh() {
		assertThat(BotCommandHandlerImpl.sparkline(prices("1", "8", "4.5"))).isEqualTo("▁█▅");
		assertThat(BotCommandHandlerImpl.sparkline(prices("5", "5"))).isEqualTo("▄▄");
		assertThat(BotCommandHandlerImpl.sparkline(prices("5"))).isEqualTo("▄");
	}

	@Test
	void unexpectedFailuresGetAGenericReply() {
		ItemService broken = mock(ItemService.class);
		given(broken.listWithLowestSeen()).willThrow(new IllegalStateException("db down"));
		BotCommandHandler handler = new BotCommandHandlerImpl(broken, context.getBean(PriceWatcherProperties.class));

		assertThat(handler.handle("/list")).isEqualTo("Something went wrong. Please try again later.");
	}

	private static String id(String addReply) {
		Matcher m = ADDED_ID.matcher(addReply);
		assertThat(m.find()).as(addReply).isTrue();
		return m.group(1);
	}

	private void observe(String itemId, String at, String price, boolean inStock) {
		jdbc.update("INSERT INTO price_observation (item_id, observed_at, price, in_stock) VALUES (?, ?, ?, ?)",
				Long.parseLong(itemId), Timestamp.from(Instant.parse(at)), price == null ? null : new BigDecimal(price), inStock);
	}

	private void scrapeReturns(ScrapeResult result) {
		given(scraper.scrape(any(Platform.class), anyString(), any())).willReturn(result);
	}

	private static List<BigDecimal> prices(String... prices) {
		return java.util.Arrays.stream(prices).map(BigDecimal::new).toList();
	}

	private static ScrapeResult lazadaPage() {
		return new ScrapeResult(false, "Test AirPods", null, "Test Shop", ItemCategory.OTHER, new BigDecimal("1290.50"),
				new BigDecimal("1500"), true, List.of());
	}

	private static ScrapeResult sheinPage() {
		return new ScrapeResult(false, "Test Tee", null, "SHEIN", ItemCategory.OTHER, new BigDecimal("259"), null, true,
				List.of("XS", "S", "M", "L", "XL"));
	}
}
