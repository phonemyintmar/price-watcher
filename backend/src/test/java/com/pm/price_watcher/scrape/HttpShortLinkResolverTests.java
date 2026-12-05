package com.pm.price_watcher.scrape;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Redirect-following logic with a fake hop: no network. */
class HttpShortLinkResolverTests {

	@Test
	void followsRedirectsUntilTheUrlLeavesShortLinkHosts() {
		List<URI> visited = new ArrayList<>();
		Map<String, String> redirects = Map.of(
				"https://shp.ee/abc", "/def", // relative Location
				"https://shp.ee/def", "https://shopee.co.th/product/1/2?utm=x");
		HttpShortLinkResolver resolver = new HttpShortLinkResolver(url -> {
			visited.add(url);
			return redirects.get(url.toString());
		});

		assertThat(resolver.resolve(URI.create("https://shp.ee/abc"))).hasToString("https://shopee.co.th/product/1/2?utm=x");
		assertThat(visited).hasSize(2); // shopee.co.th is not a short-link host, so it is not requested
	}

	@Test
	void returnsTheLinkItselfWhenItDoesNotRedirect() {
		HttpShortLinkResolver resolver = new HttpShortLinkResolver(url -> null);
		assertThat(resolver.resolve(URI.create("https://shp.ee/abc"))).hasToString("https://shp.ee/abc");
	}

	@Test
	void stopsAfterMaxHops() {
		HttpShortLinkResolver resolver = new HttpShortLinkResolver(url -> "https://shp.ee/loop");
		assertThatThrownBy(() -> resolver.resolve(URI.create("https://shp.ee/abc")))
				.isInstanceOf(ShortLinkException.class).hasMessageContaining("Too many redirects");
	}

	@Test
	void rejectsNonWebRedirectsAndWrapsNetworkErrors() {
		assertThatThrownBy(() -> new HttpShortLinkResolver(url -> "javascript:alert(1)").resolve(URI.create("https://shp.ee/a")))
				.isInstanceOf(ShortLinkException.class);
		assertThatThrownBy(() -> new HttpShortLinkResolver(url -> {
			throw new IOException("timeout");
		}).resolve(URI.create("https://shp.ee/a"))).isInstanceOf(ShortLinkException.class).hasCauseInstanceOf(IOException.class);
	}
}
