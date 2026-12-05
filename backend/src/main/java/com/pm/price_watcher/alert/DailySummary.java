package com.pm.price_watcher.alert;

import com.pm.price_watcher.item.HealthClassifier;
import com.pm.price_watcher.item.ItemHealth;
import com.pm.price_watcher.item.ItemSummary;
import com.pm.price_watcher.item.WatchedItem;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Text of the daily summary message (pure). {@link #itemLines} also suits list views such as Telegram /list. */
public final class DailySummary {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH);

	private DailySummary() {
	}

	/**
	 * Example:
	 * <pre>
	 * Daily summary, Sat 5 Dec 2026
	 * 2 items watched, 1 needs attention.
	 *
	 * #1 AirPods Pro 2 (Lazada)
	 * now ฿5,490 · lowest ฿5,290 · target ฿5,000
	 *
	 * #2 Oversized tee [M] (Shein)
	 * now ฿390 (sold out) · lowest ฿350 · no target
	 * Needs attention: Can't read page
	 * </pre>
	 *
	 * @param items  every item with its lowest in-stock price ever (ItemService.listWithLowestSeen)
	 * @param health every item's health (ItemService.healthAll); an item is flagged when
	 *               {@link HealthClassifier#needsAttention} says so (stale, can't read page, removed and not kept)
	 */
	public static String format(LocalDate date, List<ItemSummary> items, List<ItemHealth> health) {
		Map<String, ItemHealth> byId = health.stream()
				.collect(Collectors.toMap(h -> h.item().id(), Function.identity(), (a, b) -> a));
		long attention = items.stream().filter(s -> needsAttention(byId.get(s.item().id()))).count();
		StringBuilder text = new StringBuilder("Daily summary, " + DATE.format(date) + "\n");
		if (items.isEmpty()) {
			return text.append("No items watched.").toString();
		}
		text.append(items.size()).append(items.size() == 1 ? " item" : " items").append(" watched, ")
				.append(attention).append(attention == 1 ? " needs" : " need").append(" attention.");
		for (ItemSummary summary : items) {
			text.append("\n\n").append(String.join("\n", itemLines(summary, byId.get(summary.item().id()))));
		}
		return text.toString();
	}

	/** The lines of one item: name, prices, and an attention flag when needed. */
	public static List<String> itemLines(ItemSummary summary, ItemHealth health) {
		WatchedItem item = summary.item();
		String prices = "now " + AlertMessages.thb(item.currentPrice()) + (item.inStock() ? "" : " (sold out)")
				+ " · lowest " + AlertMessages.thb(summary.lowestSeen() == null ? null : summary.lowestSeen().price())
				+ " · " + AlertMessages.target(item);
		return needsAttention(health)
				? List.of(AlertMessages.itemLine(item), prices, "Needs attention: " + healthLabel(health))
				: List.of(AlertMessages.itemLine(item), prices);
	}

	private static boolean needsAttention(ItemHealth health) {
		return health != null && HealthClassifier.needsAttention(health);
	}

	/** The frontend's HEALTH_LABEL texts ("Healthy", "Can't read page", ...). */
	public static String healthLabel(ItemHealth health) {
		return switch (health.status()) {
			case OK -> "Healthy";
			case STALE -> "Stale";
			case PARSER_BROKEN -> "Can't read page";
			case DEAD_LISTING -> "Listing removed";
		};
	}
}
