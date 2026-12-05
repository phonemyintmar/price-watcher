package com.pm.price_watcher.telegram;

import com.pm.price_watcher.alert.AlertMessages;
import com.pm.price_watcher.alert.DailySummary;
import com.pm.price_watcher.config.PriceWatcherProperties;
import com.pm.price_watcher.domain.HealthStatus;
import com.pm.price_watcher.item.ItemHealth;
import com.pm.price_watcher.item.ItemService;
import com.pm.price_watcher.item.ItemSummary;
import com.pm.price_watcher.item.NewItem;
import com.pm.price_watcher.item.PriceLow;
import com.pm.price_watcher.item.PricePoint;
import com.pm.price_watcher.item.WatchedItem;
import com.pm.price_watcher.web.ApiException;
import com.pm.price_watcher.web.BadRequestException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The bot's commands, on top of {@link ItemService} (same validation and error texts as the REST API). Ids are the
 * item numbers shown as "#12"; "12" and "#12" are both accepted.
 */
@Component
public class BotCommandHandlerImpl implements BotCommandHandler {

	private static final Logger log = LoggerFactory.getLogger(BotCommandHandlerImpl.class);

	static final String ADD_USAGE = "Usage: /add <url> [target] [size=<size>]  (size is required for Shein)";
	static final String HELP = """
			Price Watcher commands:
			/list - every item: price now, lowest seen, target
			/show <id> - details of one item
			/add <url> [target] [size=<size>] - watch a product; size is required for Shein, e.g. /add <url> 590 size=M
			/history <id> - recent prices
			/remove <id> - stop watching an item
			/help - this message
			Ids are the numbers shown as #12 in /list.""";
	/** How many price points /history shows. */
	static final int HISTORY_POINTS = 20;
	private static final String SPARK_BARS = "▁▂▃▄▅▆▇█";
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ENGLISH);

	private final ItemService items;
	private final PriceWatcherProperties properties;

	public BotCommandHandlerImpl(ItemService items, PriceWatcherProperties properties) {
		this.items = items;
		this.properties = properties;
	}

	@Override
	public String handle(String text) {
		String[] words = text.strip().split("\\s+");
		// "/list@MyPriceBot" (group chats) is the same command as "/list"
		String command = words[0].toLowerCase(Locale.ROOT).replaceFirst("@.*$", "");
		List<String> args = Arrays.asList(words).subList(1, words.length);
		try {
			return switch (command) {
				case "/start", "/help" -> HELP;
				case "/list" -> list();
				case "/show" -> show(id(args, "/show"));
				case "/add" -> add(args);
				case "/history" -> history(id(args, "/history"));
				case "/remove" -> remove(id(args, "/remove"));
				default -> "Unknown command.\n\n" + HELP;
			};
		} catch (UsageException | ApiException e) {
			return e.getMessage();
		} catch (RuntimeException e) {
			log.error("Telegram command failed: {}", command, e);
			return "Something went wrong. Please try again later.";
		}
	}

	private String list() {
		List<ItemSummary> summaries = items.listWithLowestSeen();
		if (summaries.isEmpty()) {
			return "No items watched yet. Add one with /add <url>.";
		}
		Map<String, ItemHealth> health = items.healthAll().stream()
				.collect(Collectors.toMap(h -> h.item().id(), Function.identity(), (a, b) -> a));
		return summaries.size() + (summaries.size() == 1 ? " item" : " items") + " watched:\n\n" + summaries.stream()
				.map(s -> String.join("\n", DailySummary.itemLines(s, health.get(s.item().id()))))
				.collect(Collectors.joining("\n\n"));
	}

	private String show(String id) {
		ItemHealth health = items.health(id);
		WatchedItem item = health.item();
		PriceLow lowest = lowestSeen(id);
		List<String> lines = new ArrayList<>();
		lines.add(AlertMessages.itemLine(item));
		lines.add("Price: " + AlertMessages.thb(item.currentPrice())
				+ (item.originalPrice() == null ? "" : " (was " + AlertMessages.thb(item.originalPrice()) + ")")
				+ (item.inStock() ? ", in stock" : ", sold out"));
		lines.add("Lowest seen: " + (lowest == null ? "none yet" : AlertMessages.thb(lowest.price()) + " on " + time(lowest.timestamp())));
		lines.add("Target: " + (item.targetPrice() == null ? "none" : AlertMessages.thb(item.targetPrice())));
		lines.add("Health: " + DailySummary.healthLabel(health)
				+ (health.status() == HealthStatus.OK ? "" : " - " + String.join("; ", health.reasons())));
		lines.add("Last checked: " + (item.lastCheckedAt() == null ? "never" : time(item.lastCheckedAt())));
		Instant now = Instant.now();
		if (item.silencedAt(now)) {
			lines.add(item.muted() ? "Alerts: muted" : "Alerts: snoozed until " + time(item.snoozedUntil()));
		}
		if (!item.notes().isBlank()) {
			lines.add("Notes: " + item.notes());
		}
		lines.add(item.url());
		return String.join("\n", lines);
	}

	private String add(List<String> args) {
		if (args.isEmpty()) {
			throw new UsageException(ADD_USAGE);
		}
		String variant = null;
		BigDecimal target = null;
		for (String arg : args.subList(1, args.size())) {
			if (arg.regionMatches(true, 0, "size=", 0, 5)) {
				variant = arg.substring(5);
			} else if (target == null) {
				target = parseTarget(arg);
			} else {
				throw new UsageException("Too many arguments.\n" + ADD_USAGE);
			}
		}
		WatchedItem item;
		try {
			item = items.add(new NewItem(args.getFirst(), variant, target, null));
		} catch (BadRequestException e) {
			throw new UsageException(e.getMessage() + "\n" + ADD_USAGE);
		}
		return "Now watching " + AlertMessages.itemLine(item) + "\nPrice: " + AlertMessages.thb(item.currentPrice())
				+ (item.inStock() ? "" : " (sold out)") + " (" + AlertMessages.target(item) + ")";
	}

	private String history(String id) {
		WatchedItem item = items.get(id);
		List<PricePoint> all = items.history(id, null, null);
		if (all.isEmpty()) {
			return AlertMessages.itemLine(item) + "\nNo prices recorded yet.";
		}
		List<PricePoint> recent = all.subList(Math.max(0, all.size() - HISTORY_POINTS), all.size());
		List<BigDecimal> prices = recent.stream().map(PricePoint::price).toList();
		StringBuilder text = new StringBuilder(AlertMessages.itemLine(item))
				.append("\nLast ").append(recent.size()).append(recent.size() == 1 ? " price" : " prices")
				.append(" (").append(properties.zone()).append("), oldest first:\n")
				.append(sparkline(prices)).append("\nlow ").append(AlertMessages.thb(prices.stream().min(BigDecimal::compareTo).orElseThrow()))
				.append(" · high ").append(AlertMessages.thb(prices.stream().max(BigDecimal::compareTo).orElseThrow()))
				.append("\n");
		for (PricePoint p : recent) {
			text.append("\n").append(time(p.timestamp())).append("  ").append(AlertMessages.thb(p.price()))
					.append(p.inStock() ? "" : " (sold out)");
		}
		return text.toString();
	}

	private String remove(String id) {
		WatchedItem item = items.get(id);
		items.delete(id);
		return "Stopped watching " + AlertMessages.itemLine(item) + ".";
	}

	/** One bar per price, scaled between the lowest and highest; all equal = a flat middle line. */
	static String sparkline(List<BigDecimal> prices) {
		BigDecimal min = prices.stream().min(BigDecimal::compareTo).orElseThrow();
		BigDecimal max = prices.stream().max(BigDecimal::compareTo).orElseThrow();
		double range = max.subtract(min).doubleValue();
		StringBuilder bars = new StringBuilder();
		for (BigDecimal price : prices) {
			int level = range == 0 ? 3 : (int) Math.round(price.subtract(min).doubleValue() / range * (SPARK_BARS.length() - 1));
			bars.append(SPARK_BARS.charAt(level));
		}
		return bars.toString();
	}

	private @Nullable PriceLow lowestSeen(String id) {
		// shortcut: loads every item's low to pick one, fine for a personal watchlist; add a per-item query if it grows
		return items.listWithLowestSeen().stream().filter(s -> s.item().id().equals(id)).findFirst()
				.map(ItemSummary::lowestSeen).orElse(null);
	}

	/** The single id argument: "12" or "#12". */
	private static String id(List<String> args, String command) {
		if (args.size() != 1 || !args.getFirst().matches("#?\\d{1,18}")) {
			throw new UsageException("Usage: " + command + " <id>  (the number shown as #12 in /list)");
		}
		return args.getFirst().replace("#", "");
	}

	/** "1290", "1,290.50", "฿1290". */
	private static BigDecimal parseTarget(String arg) {
		try {
			return new BigDecimal(arg.replace(",", "").replace("฿", ""));
		} catch (NumberFormatException e) {
			throw new UsageException("Target price must be a number in baht, e.g. 1290.\n" + ADD_USAGE);
		}
	}

	private String time(Instant instant) {
		return TIME.format(instant.atZone(properties.zone()));
	}

	/** Bad arguments; the message is the reply. */
	private static class UsageException extends RuntimeException {

		UsageException(String message) {
			super(message);
		}
	}
}
