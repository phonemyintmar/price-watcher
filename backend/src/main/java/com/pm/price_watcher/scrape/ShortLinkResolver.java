package com.pm.price_watcher.scrape;

import java.net.URI;

/** Turns a share/short link (shp.ee, s.lazada.co.th, ...) into the product page url it redirects to. */
public interface ShortLinkResolver {

	/**
	 * @return the url the redirects end at (still to be platform-checked by the caller)
	 * @throws ShortLinkException when the link cannot be followed
	 */
	URI resolve(URI shortLink);
}
