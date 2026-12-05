package com.pm.price_watcher.item;

import com.pm.price_watcher.domain.AlertRuleKind;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.domain.ProductUrls;
import com.pm.price_watcher.persistence.AlertRuleEntity;
import com.pm.price_watcher.persistence.AlertRuleRepository;
import com.pm.price_watcher.persistence.PriceObservationEntity;
import com.pm.price_watcher.persistence.PriceObservationRepository;
import com.pm.price_watcher.persistence.ScheduleSettingsEntity;
import com.pm.price_watcher.persistence.ScheduleSettingsRepository;
import com.pm.price_watcher.persistence.WatchedItemEntity;
import com.pm.price_watcher.persistence.WatchedItemRepository;
import com.pm.price_watcher.scrape.ProductScraper;
import com.pm.price_watcher.scrape.ScrapeException;
import com.pm.price_watcher.scrape.ScrapeResult;
import com.pm.price_watcher.scrape.ShortLinkException;
import com.pm.price_watcher.scrape.ShortLinkResolver;
import com.pm.price_watcher.web.ApiException;
import com.pm.price_watcher.web.BadRequestException;
import com.pm.price_watcher.web.ConflictException;
import com.pm.price_watcher.web.NotFoundException;
import org.hibernate.exception.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ItemServiceImpl implements ItemService {

	private static final Logger log = LoggerFactory.getLogger(ItemServiceImpl.class);

	/** Rules every new item starts with, in this order (frontend DEFAULT_ALERT_RULES). */
	private static final List<AlertRuleKind> DEFAULT_RULE_KINDS = List.of(AlertRuleKind.AT_OR_BELOW_TARGET,
			AlertRuleKind.PERCENT_DROP, AlertRuleKind.ALL_TIME_LOW, AlertRuleKind.BACK_IN_STOCK, AlertRuleKind.PRICE_INCREASE);
	private static final double DEFAULT_PERCENT_DROP = 10;
	private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99"); // NUMERIC(12,2)
	private static final String SHORT_LINK_FAILED = "Could not open that short link. Paste the full product link instead.";
	private static final String DUPLICATE = "You are already watching this item.";
	private static final String UNIQUE_URL_VARIANT = "uq_watched_item_url_variant";
	private static final String BAD_TARGET = "Target price must be a positive amount in baht.";
	// Inclusive history bounds used when the caller leaves an end open (within Postgres timestamptz range).
	private static final Instant HISTORY_START = Instant.EPOCH;
	private static final Instant HISTORY_END = Instant.parse("9999-12-31T23:59:59Z");

	private final WatchedItemRepository items;
	private final PriceObservationRepository observations;
	private final AlertRuleRepository alertRules;
	private final ScheduleSettingsRepository schedule;
	private final ItemCheckService checks;
	private final ProductScraper scraper;
	private final ShortLinkResolver shortLinks;

	public ItemServiceImpl(WatchedItemRepository items, PriceObservationRepository observations,
			AlertRuleRepository alertRules, ScheduleSettingsRepository schedule, ItemCheckService checks,
			ProductScraper scraper, ShortLinkResolver shortLinks) {
		this.items = items;
		this.observations = observations;
		this.alertRules = alertRules;
		this.schedule = schedule;
		this.checks = checks;
		this.scraper = scraper;
		this.shortLinks = shortLinks;
	}

	@Override
	@Transactional(readOnly = true)
	public List<WatchedItem> list() {
		return items.findAllOrdered().stream().map(WatchedItem::from).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<ItemSummary> listWithLowestSeen() {
		Map<Long, PriceObservationEntity> lows = observations.findLowestInStockPerItem().stream()
				.collect(Collectors.toMap(PriceObservationEntity::getItemId, Function.identity()));
		return items.findAllOrdered().stream().map(item -> {
			PriceObservationEntity low = lows.get(item.getId());
			return new ItemSummary(WatchedItem.from(item), low == null ? null : new PriceLow(low.getPrice(), low.getObservedAt()));
		}).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public WatchedItem get(String id) {
		return WatchedItem.from(find(id));
	}

	@Override
	public UrlPreview preview(@Nullable String url) {
		Page page = fetch(url, null);
		ScrapeResult r = page.result();
		return new UrlPreview(page.url(), page.platform(), Objects.requireNonNullElse(r.title(), ""), r.imageUrl(), r.shop(),
				page.category(), r.price(), r.originalPrice(), r.inStock(), r.variantOptions(), page.platform() == Platform.SHEIN);
	}

	// shortcut: the page is scraped inside the transaction (holds a DB connection meanwhile), fine for the mock;
	// fetch before opening the transaction when the real browser scraper makes it slow.
	@Override
	@Transactional
	public WatchedItem add(NewItem input) {
		String variant = input.variant() == null || input.variant().isBlank() ? null : input.variant().trim();
		Page page = fetch(input.url(), variant);
		List<String> sizes = page.result().variantOptions();
		if (page.platform() == Platform.SHEIN && (variant == null || !sizes.contains(variant))) {
			throw new BadRequestException("Pick a size: " + String.join(", ", sizes) + ".");
		}
		BigDecimal target = targetPrice(input.targetPrice());
		if (items.isWatched(page.url(), Objects.requireNonNullElse(variant, ""))) {
			throw new ConflictException(DUPLICATE);
		}

		Instant now = now();
		WatchedItemEntity item = new WatchedItemEntity();
		item.setPlatform(page.platform());
		item.setUrl(page.url());
		item.setVariant(variant);
		item.setTitle(Objects.requireNonNullElse(page.result().title(), page.url()));
		item.setImageUrl(page.result().imageUrl());
		item.setShop(page.result().shop());
		item.setCategory(page.category());
		item.setTargetPrice(target);
		item.setInStock(page.result().inStock());
		item.setNotes(Objects.requireNonNullElse(input.notes(), ""));
		item.setCreatedAt(now);
		try {
			items.save(item); // IDENTITY id: inserts right away
		} catch (DataIntegrityViolationException e) {
			// a concurrent add (web + Telegram) got past the isWatched check first
			if (e.getCause() instanceof ConstraintViolationException c && UNIQUE_URL_VARIANT.equals(c.getConstraintName())) {
				throw new ConflictException(DUPLICATE);
			}
			throw e;
		}
		alertRules.saveAll(defaultRules(item.getId()));
		return checks.record(item, page.result(), now);
	}

	@Override
	@Transactional
	public WatchedItem update(String id, ItemUpdate update) {
		WatchedItemEntity item = find(id);
		if (update.isTargetPriceSet()) {
			item.setTargetPrice(targetPrice(update.getTargetPrice()));
		}
		if (update.getNotes() != null) {
			item.setNotes(update.getNotes());
		}
		return WatchedItem.from(items.save(item));
	}

	@Override
	@Transactional
	public void delete(String id) {
		items.delete(find(id)); // history, alert rules/state and group memberships go by ON DELETE CASCADE
	}

	@Override
	@Transactional(readOnly = true)
	public List<PricePoint> history(String id, @Nullable Instant from, @Nullable Instant to) {
		WatchedItemEntity item = find(id);
		return observations.findPricedBetween(item.getId(), Objects.requireNonNullElse(from, HISTORY_START),
				Objects.requireNonNullElse(to, HISTORY_END)).stream().map(PricePoint::from).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public ItemHealth health(String id) {
		return HealthClassifier.classify(WatchedItem.from(find(id)), intervalHours(), Instant.now());
	}

	@Override
	@Transactional(readOnly = true)
	public List<ItemHealth> healthAll() {
		double intervalHours = intervalHours();
		Instant now = Instant.now();
		return items.findAllOrdered().stream()
				.map(item -> HealthClassifier.classify(WatchedItem.from(item), intervalHours, now)).toList();
	}

	@Override
	public ItemHealth check(String id) {
		WatchedItem item = checks.check(find(id).getId());
		return HealthClassifier.classify(item, intervalHours(), Instant.now());
	}

	@Override
	public List<ItemHealth> checkAll() {
		for (long id : items.findAllIds()) {
			try {
				checks.check(id); // own transaction per item: one failure doesn't undo the others
			} catch (NotFoundException e) {
				// deleted meanwhile
			} catch (RuntimeException e) {
				log.error("Check of item {} failed", id, e);
			}
		}
		return healthAll();
	}

	@Override
	@Transactional
	public WatchedItem keep(String id) {
		WatchedItemEntity item = find(id);
		if (item.getListingStatus() != ListingStatus.REMOVED) {
			throw new ConflictException("Only removed listings can be kept.");
		}
		item.setRemovalDismissed(true);
		return WatchedItem.from(items.save(item));
	}

	@Override
	@Transactional
	public WatchedItem snooze(String id, @Nullable Double days) {
		WatchedItemEntity item = find(id); // 404 before 400, like the frontend mock
		if (days == null || days != Math.rint(days) || days < 1 || days > MAX_SNOOZE_DAYS) {
			throw new BadRequestException("Snooze for 1 to " + MAX_SNOOZE_DAYS + " whole days.");
		}
		item.setSnoozedUntil(now().plus(days.longValue(), ChronoUnit.DAYS));
		return WatchedItem.from(items.save(item));
	}

	@Override
	@Transactional
	public WatchedItem mute(String id) {
		WatchedItemEntity item = find(id);
		item.setMuted(true);
		return WatchedItem.from(items.save(item));
	}

	@Override
	@Transactional
	public WatchedItem unmute(String id) {
		WatchedItemEntity item = find(id);
		item.setMuted(false);
		item.setSnoozedUntil(null);
		return WatchedItem.from(items.save(item));
	}

	/** The page behind a pasted link: canonical url, platform and what the scraper found there. */
	private record Page(String url, Platform platform, ScrapeResult result) {

		/** Shein items are always clothing. */
		ItemCategory category() {
			return platform == Platform.SHEIN ? ItemCategory.CLOTHING : result.category();
		}
	}

	/** Parses the link, resolves a short link, checks the platform and scrapes the page. */
	private Page fetch(@Nullable String input, @Nullable String variant) {
		URI url = ProductUrls.parse(input);
		if (url != null && ProductUrls.isShortLink(url)) {
			try {
				url = shortLinks.resolve(url);
			} catch (ShortLinkException e) {
				log.info("Short link {} not resolved: {}", input, e.getMessage());
				throw new BadRequestException(SHORT_LINK_FAILED);
			}
			if (ProductUrls.isShortLink(url)) { // did not redirect off the short host (e.g. a JS/app-link page)
				log.info("Short link {} did not lead to a product page: {}", input, url);
				throw new BadRequestException(SHORT_LINK_FAILED);
			}
		}
		Platform platform = url == null ? null : ProductUrls.detectPlatform(url);
		if (platform == null) {
			throw new BadRequestException(ProductUrls.UNSUPPORTED_MESSAGE);
		}
		String canonical = ProductUrls.canonical(url);
		ScrapeResult result;
		try {
			result = scraper.scrape(platform, canonical, variant);
		} catch (ScrapeException e) {
			throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not read the product page: " + e.getMessage());
		}
		if (result.listingRemoved()) {
			throw new BadRequestException("That listing no longer exists. Check the link.");
		}
		return new Page(canonical, platform, result);
	}

	/** Validates an optional target price (positive, fits NUMERIC(12,2)), rounded to satang. */
	private static @Nullable BigDecimal targetPrice(@Nullable BigDecimal target) {
		if (target == null) {
			return null;
		}
		BigDecimal rounded = target.setScale(2, RoundingMode.HALF_UP);
		if (rounded.signum() <= 0 || rounded.compareTo(MAX_PRICE) > 0) {
			throw new BadRequestException(BAD_TARGET);
		}
		return rounded;
	}

	private static List<AlertRuleEntity> defaultRules(long itemId) {
		return DEFAULT_RULE_KINDS.stream().map(kind -> {
			AlertRuleEntity rule = new AlertRuleEntity();
			rule.setItemId(itemId);
			rule.setPosition(DEFAULT_RULE_KINDS.indexOf(kind));
			rule.setKind(kind);
			// target, all-time low and back in stock on; % drop (10%) and price increase off
			rule.setEnabled(kind != AlertRuleKind.PERCENT_DROP && kind != AlertRuleKind.PRICE_INCREASE);
			rule.setPercent(kind == AlertRuleKind.PERCENT_DROP ? DEFAULT_PERCENT_DROP : null);
			return rule;
		}).toList();
	}

	private WatchedItemEntity find(String id) {
		try {
			return items.findById(Long.parseLong(id)).orElseThrow(() -> new NotFoundException("Item " + id + " not found."));
		} catch (NumberFormatException e) {
			throw new NotFoundException("Item " + id + " not found.");
		}
	}

	private double intervalHours() {
		return schedule.findById(ScheduleSettingsEntity.SINGLETON_ID).orElseThrow().getIntervalHours();
	}

	private static Instant now() {
		return Instant.now().truncatedTo(ChronoUnit.MILLIS);
	}
}
