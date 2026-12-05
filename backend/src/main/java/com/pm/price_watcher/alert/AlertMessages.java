package com.pm.price_watcher.alert;

import com.pm.price_watcher.domain.Money;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.item.ItemCheckService;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

/** Plain-text notification texts (one message per check, listing every alert it raised). */
public final class AlertMessages {

	private AlertMessages() {
	}

	/**
	 * Example:
	 * <pre>
	 * Target price reached; New all-time low
	 * #12 AirPods Pro 2 (Lazada)
	 * Price: ฿5,990 → ฿5,490 (target ฿5,500)
	 * https://www.lazada.co.th/products/...
	 * </pre>
	 *
	 * @param oldPrice price at the previous priced check (null = unknown)
	 * @param newPrice price found by this check (null = none found)
	 */
	public static String format(WatchedItem item, List<Alert> alerts, @Nullable BigDecimal oldPrice,
			@Nullable BigDecimal newPrice) {
		String headline = alerts.stream().map(AlertMessages::headline).collect(Collectors.joining("; "));
		String price = newPrice == null
				? "Last known price: " + thb(item.currentPrice())
				: "Price: " + (oldPrice == null ? "" : thb(oldPrice) + " → ") + thb(newPrice);
		return headline + "\n" + itemLine(item) + "\n" + price + " (" + target(item) + ")\n" + item.url();
	}

	/** "#12 AirPods Pro 2 [M] (Lazada)": id, title, Shein size if any, platform. */
	public static String itemLine(WatchedItem item) {
		return "#" + item.id() + " " + item.title() + (item.variant() == null ? "" : " [" + item.variant() + "]")
				+ " (" + platform(item.platform()) + ")";
	}

	/** "target ฿5,500" or "no target". */
	public static String target(WatchedItem item) {
		return item.targetPrice() == null ? "no target" : "target " + thb(item.targetPrice());
	}

	/** "฿1,290", or "unknown" for no price. */
	public static String thb(@Nullable BigDecimal price) {
		return price == null ? "unknown" : Money.formatThb(price);
	}

	/** "Lazada", "Shopee", "Shein" (the frontend's labels). */
	public static String platform(Platform platform) {
		String name = platform.name();
		return name.charAt(0) + name.substring(1).toLowerCase();
	}

	private static String headline(Alert alert) {
		return switch (alert.type()) {
			case AT_OR_BELOW_TARGET -> "Target price reached";
			case ALL_TIME_LOW -> "New all-time low";
			case BACK_IN_STOCK -> "Back in stock";
			case PERCENT_DROP -> "Price dropped " + percent(alert.percent()) + "% or more";
			case PRICE_INCREASE -> "Price went up";
			case SCRAPER_BROKEN -> "Can't read the price: no price found in "
					+ ItemCheckService.PARSER_BROKEN_AFTER_NO_PRICE_CHECKS + " checks in a row";
		};
	}

	/** 10.0 -> "10", 12.5 -> "12.5". */
	private static String percent(@Nullable Double percent) {
		return percent == null ? "?" : BigDecimal.valueOf(percent).stripTrailingZeros().toPlainString();
	}
}
