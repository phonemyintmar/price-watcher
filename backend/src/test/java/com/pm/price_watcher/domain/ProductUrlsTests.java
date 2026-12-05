package com.pm.price_watcher.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

/** Platform detection and url rules (mirrors the frontend's platform.test.ts). */
class ProductUrlsTests {

	@ParameterizedTest
	@CsvSource({
			"https://www.lazada.co.th/products/airpods-i123.html, LAZADA",
			"lazada.co.th/products/x.html, LAZADA",
			"  https://c.lazada.co.th/t/abc  , LAZADA",
			"http://s.lazada.co.th/s.abc, LAZADA",
			"https://shopee.co.th/Apple-AirPods-i.1.2, SHOPEE",
			"HTTPS://WWW.SHOPEE.CO.TH/x, SHOPEE",
			"https://th.shein.com/skirt-p-123.html, SHEIN",
			"https://www.th.shein.com/skirt-p-123.html, SHEIN",
			"m.shein.com/x, SHEIN"})
	void detectsSupportedPlatforms(String input, Platform expected) {
		assertThat(ProductUrls.detectPlatform(ProductUrls.parse(input))).isEqualTo(expected);
	}

	@ParameterizedTest
	@ValueSource(strings = {"https://lazada.co.th.evil.com/x", "https://evillazada.co.th/x", "https://shein.com/x",
			"https://us.shein.com/x", "https://www.lazada.com.my/x", "https://shp.ee/abc", "https://example.com"})
	void rejectsOtherHosts(String input) {
		assertThat(ProductUrls.detectPlatform(ProductUrls.parse(input))).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "   ", "ftp://lazada.co.th/x", "javascript:alert(1)", "https://", "not a url at all"})
	void rejectsNonWebInput(String input) {
		assertThat(ProductUrls.parse(input)).isNull();
	}

	@Test
	void recognisesShortLinkHosts() {
		assertThat(ProductUrls.isShortLink(URI.create("https://shp.ee/abc"))).isTrue();
		assertThat(ProductUrls.isShortLink(URI.create("https://s.lazada.co.th/s.x"))).isTrue();
		assertThat(ProductUrls.isShortLink(URI.create("https://www.lazada.co.th/products/x.html"))).isFalse();
	}

	@Test
	void canonicalDropsQueryAndFragmentAndDefaultPort() {
		assertThat(ProductUrls.canonical(ProductUrls.parse("https://WWW.Lazada.co.th:443/products/a-i1.html?spm=x#top")))
				.isEqualTo("https://www.lazada.co.th/products/a-i1.html");
		assertThat(ProductUrls.canonical(ProductUrls.parse("shopee.co.th"))).isEqualTo("https://shopee.co.th/");
		assertThat(ProductUrls.canonical(ProductUrls.parse("http://shopee.co.th:8080/a/../b"))).isEqualTo("http://shopee.co.th:8080/b");
	}
}
