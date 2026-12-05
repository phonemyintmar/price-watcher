package com.pm.price_watcher.scrape;

import com.pm.price_watcher.domain.ProductUrls;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Follows HTTP redirects one hop at a time (GET, body discarded) until the url leaves the short-link hosts or a
 * response is not a redirect. Bounded by {@link #MAX_HOPS} and a per-request timeout. Not scraping: no browser,
 * no login. JavaScript/meta-refresh redirects are not followed.
 */
@Component
public class HttpShortLinkResolver implements ShortLinkResolver {

	static final int MAX_HOPS = 5;
	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	/** One request: the redirect target (raw Location header) or null when the response is not a redirect. */
	@FunctionalInterface
	interface Hop {
		@Nullable String redirectLocation(URI url) throws IOException, InterruptedException;
	}

	private final Hop hop;

	public HttpShortLinkResolver() {
		this(HttpShortLinkResolver::fetchLocation);
	}

	/** Tests pass a fake hop, so no network is used. */
	HttpShortLinkResolver(Hop hop) {
		this.hop = hop;
	}

	@Override
	public URI resolve(URI shortLink) {
		URI current = shortLink;
		for (int hops = 0; ProductUrls.isShortLink(current); hops++) {
			if (hops == MAX_HOPS) {
				throw new ShortLinkException("Too many redirects from " + shortLink);
			}
			String location = location(current);
			if (location == null) {
				return current; // no redirect: the caller decides whether this url is usable
			}
			current = next(current, location);
		}
		return current;
	}

	/** Resolves a (possibly relative) Location against the current url; only http(s) targets are accepted. */
	static URI next(URI current, String location) {
		try {
			URI next = current.resolve(location.trim());
			if (!"http".equalsIgnoreCase(next.getScheme()) && !"https".equalsIgnoreCase(next.getScheme())) {
				throw new ShortLinkException("Redirect to a non-web url: " + location);
			}
			return next;
		} catch (IllegalArgumentException e) {
			throw new ShortLinkException("Bad redirect location: " + location, e);
		}
	}

	private @Nullable String location(URI url) {
		try {
			return hop.redirectLocation(url);
		} catch (IOException e) {
			throw new ShortLinkException("Could not open " + url, e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new ShortLinkException("Interrupted while opening " + url, e);
		}
	}

	// A client per call: short links are only resolved when a user adds/previews an item, so this is rare.
	private static @Nullable String fetchLocation(URI url) throws IOException, InterruptedException {
		try (HttpClient client = HttpClient.newBuilder()
				.followRedirects(HttpClient.Redirect.NEVER).connectTimeout(TIMEOUT).build()) {
			HttpRequest request = HttpRequest.newBuilder(url).timeout(TIMEOUT).GET()
					.header("User-Agent", "Mozilla/5.0 (compatible; price-watcher)").build();
			HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
			boolean redirect = response.statusCode() / 100 == 3;
			return redirect ? response.headers().firstValue("Location").orElse(null) : null;
		}
	}
}
