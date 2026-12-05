package com.pm.price_watcher.scrape;

import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class MockProductScraperTests {

	private static final String URL = "https://shopee.co.th/Apple-AirPods-Pro-2-i.123.456";

	@Test
	void sameUrlLooksLikeTheSameProduct() {
		MockProductScraper scraper = scraper(0, 0, 0);
		ScrapeResult first = scraper.scrape(Platform.SHOPEE, URL, null);
		ScrapeResult again = new MockProductScraper(new MockScraperProperties(0, 0, 0), new Random(2)).scrape(Platform.SHOPEE, URL, null);

		assertThat(first.title()).isEqualTo("Apple AirPods Pro 2");
		assertThat(first.price()).isEqualTo(BigDecimal.valueOf(MockProductScraper.basePrice(URL))).isEqualTo(again.price());
		assertThat(first.inStock()).isTrue();
		assertThat(first.listingRemoved()).isFalse();
		assertThat(first.variantOptions()).isEmpty();
		assertThat(first.category()).isEqualTo(ItemCategory.OTHER);
	}

	@Test
	void priceWalksInSmallStepsWithinBounds() {
		MockProductScraper scraper = scraper(0, 0, 3);
		long base = MockProductScraper.basePrice(URL);
		long previous = base;
		for (int i = 0; i < 200; i++) {
			long price = scraper.scrape(Platform.SHOPEE, URL, null).price().longValueExact();
			assertThat(Math.abs(price - previous)).isLessThanOrEqualTo(Math.round(previous * 0.03) + 1);
			assertThat(price).isBetween(Math.round(base * 0.7), Math.round(base * 1.3));
			previous = price;
		}
	}

	@Test
	void probabilitiesForceOutOfStockAndNoPrice() {
		ScrapeResult result = scraper(1, 1, 0).scrape(Platform.LAZADA, "https://www.lazada.co.th/products/x.html", null);
		assertThat(result.inStock()).isFalse();
		assertThat(result.price()).isNull();
		assertThat(result.title()).isEqualTo("Lazada product");
	}

	@Test
	void sheinOffersSizes() {
		ScrapeResult result = scraper(0, 0, 0).scrape(Platform.SHEIN, "https://th.shein.com/Black-Oversized-Tee-p-123.html", "M");
		assertThat(result.title()).isEqualTo("Black Oversized Tee");
		assertThat(result.variantOptions()).containsExactly("XS", "S", "M", "L", "XL");
		assertThat(result.category()).isEqualTo(ItemCategory.CLOTHING);
	}

	private static MockProductScraper scraper(double outOfStock, double noPrice, double step) {
		return new MockProductScraper(new MockScraperProperties(outOfStock, noPrice, step), new Random(1));
	}
}
