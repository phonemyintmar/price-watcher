package com.pm.price_watcher.domain;

import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Product link rules, ported from the frontend's {@code domain/platform.ts}: parsing pasted input, platform
 * detection by host, short-link hosts and the canonical form stored for an item.
 */
public final class ProductUrls {

	public static final String UNSUPPORTED_MESSAGE = "Only Lazada, Shopee and Shein Thailand product links are supported.";

	private static final Pattern HAS_SCHEME = Pattern.compile("^[a-z][a-z\\d+.-]*:", Pattern.CASE_INSENSITIVE);
	// shein.com serves every country, so only the Thai and mobile hosts are accepted.
	private static final Set<String> SHEIN_HOSTS = Set.of("th.shein.com", "m.shein.com");
	// Redirect-only hosts: resolve them to the product page before detecting the platform / scraping.
	private static final Set<String> SHORT_LINK_HOSTS = Set.of("shp.ee", "s.shopee.co.th", "s.lazada.co.th", "c.lazada.co.th");

	private ProductUrls() {
	}

	/**
	 * Parses pasted input: trims it and adds {@code https://} when it has no scheme.
	 *
	 * @return the URL, or null when it is not an http(s) URL with a host
	 */
	public static @Nullable URI parse(@Nullable String input) {
		if (input == null || input.isBlank()) {
			return null;
		}
		String raw = input.trim();
		try {
			URI uri = new URI(HAS_SCHEME.matcher(raw).find() ? raw : "https://" + raw);
			boolean http = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
			return http && uri.getHost() != null ? uri : null;
		} catch (URISyntaxException e) {
			return null;
		}
	}

	/** Platform of a product URL by its host (exact host or subdomain; lookalikes rejected), or null if unsupported. */
	public static @Nullable Platform detectPlatform(URI url) {
		String host = host(url);
		if (matches(host, "lazada.co.th")) {
			return Platform.LAZADA;
		}
		if (matches(host, "shopee.co.th")) {
			return Platform.SHOPEE;
		}
		return SHEIN_HOSTS.contains(host) ? Platform.SHEIN : null;
	}

	/** True for share/short-link hosts (shp.ee, s.lazada.co.th, ...) that only redirect to the real product page. */
	public static boolean isShortLink(URI url) {
		return SHORT_LINK_HOSTS.contains(host(url));
	}

	/** Canonical form stored for an item: scheme + host (+ non-default port) + path; query and fragment dropped. */
	public static String canonical(URI url) {
		URI normalized = url.normalize();
		String scheme = normalized.getScheme().toLowerCase(Locale.ROOT);
		int port = normalized.getPort();
		boolean defaultPort = port == -1 || (port == 80 && scheme.equals("http")) || (port == 443 && scheme.equals("https"));
		String path = normalized.getRawPath() == null || normalized.getRawPath().isEmpty() ? "/" : normalized.getRawPath();
		return scheme + "://" + normalized.getHost().toLowerCase(Locale.ROOT) + (defaultPort ? "" : ":" + port) + path;
	}

	/** Lowercased host without a leading "www.". */
	private static String host(URI url) {
		String host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.ROOT);
		return host.startsWith("www.") ? host.substring(4) : host;
	}

	private static boolean matches(String host, String domain) {
		return host.equals(domain) || host.endsWith("." + domain);
	}
}
