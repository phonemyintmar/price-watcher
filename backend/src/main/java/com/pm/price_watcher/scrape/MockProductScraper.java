package com.pm.price_watcher.scrape;

import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MOCK scraper: no network. REPLACEMENT POINT for the real Playwright scraper (logged-in browser profile per platform,
 * one parser per site); see docs/BACKEND.md "Mock scraper".
 * <p>
 * Data is derived from the url, like the frontend mock: the title comes from the url slug and the base price from a
 * hash of the url, so the same link always looks like the same product. Each visit moves the price a small random
 * step (remembered in memory per url + variant, lost on restart), and with small configured probabilities the item is
 * sold out or no price is found. Listings are never reported removed.
 */
@Component
public class MockProductScraper implements ProductScraper {

	static final List<String> SHEIN_SIZES = List.of("XS", "S", "M", "L", "XL");
	private static final Pattern SLUG_ID_SUFFIX = Pattern.compile("-(i\\.?[\\d.]+|p-\\d+)$");
	private static final Pattern WORD_START = Pattern.compile("\\b\\w");

	private final MockScraperProperties properties;
	private final RandomGenerator random;
	private final Map<String, Long> lastPrices = new ConcurrentHashMap<>();

	@Autowired
	public MockProductScraper(MockScraperProperties properties) {
		this(properties, new Random());
	}

	/** Tests pass a seeded generator. */
	MockProductScraper(MockScraperProperties properties, RandomGenerator random) {
		this.properties = properties;
		this.random = random;
	}

	@Override
	public ScrapeResult scrape(Platform platform, String url, @Nullable String variant) {
		long base = basePrice(url);
		long price = lastPrices.merge(url + "|" + variant, base, (last, ignored) -> step(last, base));
		boolean shein = platform == Platform.SHEIN;
		boolean inStock = random.nextDouble() >= properties.outOfStockProbability();
		boolean noPrice = random.nextDouble() < properties.noPriceProbability();
		return new ScrapeResult(false, title(platform, url), null, shein ? "SHEIN" : "Mock Shop",
				shein ? ItemCategory.CLOTHING : ItemCategory.OTHER,
				noPrice ? null : BigDecimal.valueOf(price),
				hash(url) % 2 == 1 ? BigDecimal.valueOf(Math.round(base * 1.4)) : null,
				inStock, shein ? SHEIN_SIZES : List.of());
	}

	/** Plausible THB price 99..4998, stable per url. */
	static long basePrice(String url) {
		return 99 + hash(url) % 4900;
	}

	/** Random step of at most maxStepPercent, kept within 70%..130% of the base price so it never drifts away. */
	private long step(long last, long base) {
		double factor = 1 + (random.nextDouble() * 2 - 1) * properties.maxStepPercent() / 100;
		return Math.clamp(Math.round(last * factor), Math.round(base * 0.7), Math.round(base * 1.3));
	}

	/** Title from the url slug ("apple-airpods-pro-2-i.123.456" -> "Apple Airpods Pro 2"), else "Lazada product". */
	static String title(Platform platform, String url) {
		String path = URI.create(url).getRawPath();
		String last = path == null ? "" : path.substring(path.lastIndexOf('/') + 1);
		String slug = SLUG_ID_SUFFIX.matcher(URLDecoder.decode(last, StandardCharsets.UTF_8).replaceAll("\\.html$", ""))
				.replaceAll("").replaceAll("[-_]+", " ").trim();
		if (slug.length() <= 3) {
			String name = platform.name();
			return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT) + " product";
		}
		Matcher words = WORD_START.matcher(slug);
		return words.replaceAll(m -> m.group().toUpperCase(Locale.ROOT));
	}

	private static long hash(String url) {
		return Integer.toUnsignedLong(url.hashCode());
	}
}
