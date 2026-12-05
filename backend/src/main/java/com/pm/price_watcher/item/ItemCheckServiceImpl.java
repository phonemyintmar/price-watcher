package com.pm.price_watcher.item;

import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.item.ItemCheckedEvent.Observation;
import com.pm.price_watcher.persistence.ItemAlertStateEntity;
import com.pm.price_watcher.persistence.ItemAlertStateRepository;
import com.pm.price_watcher.persistence.PriceObservationEntity;
import com.pm.price_watcher.persistence.PriceObservationRepository;
import com.pm.price_watcher.persistence.WatchedItemEntity;
import com.pm.price_watcher.persistence.WatchedItemRepository;
import com.pm.price_watcher.scrape.ProductScraper;
import com.pm.price_watcher.scrape.ScrapeException;
import com.pm.price_watcher.scrape.ScrapeResult;
import com.pm.price_watcher.web.NotFoundException;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Listing-status transitions per check:
 * <ul>
 * <li>removed page: REMOVED, lastError "Listing not found (404).", nothing recorded;</li>
 * <li>no price: observation with a null price, lastError "Price element not found on page.", and PARSER_BROKEN once
 * {@link #PARSER_BROKEN_AFTER_NO_PRICE_CHECKS} such checks happen in a row (a REMOVED listing stays REMOVED);</li>
 * <li>price found: ACTIVE again (also recovers REMOVED, clearing removalDismissed), price/stock updated, lastSuccessAt = now, lastError cleared, streak reset;</li>
 * <li>page not fetched ({@link ScrapeException}): only lastCheckedAt and lastError change.</li>
 * </ul>
 */
@Service
public class ItemCheckServiceImpl implements ItemCheckService {

	private final WatchedItemRepository items;
	private final PriceObservationRepository observations;
	private final ItemAlertStateRepository alertStates;
	private final ProductScraper scraper;
	private final ApplicationEventPublisher events;

	public ItemCheckServiceImpl(WatchedItemRepository items, PriceObservationRepository observations,
			ItemAlertStateRepository alertStates, ProductScraper scraper, ApplicationEventPublisher events) {
		this.items = items;
		this.observations = observations;
		this.alertStates = alertStates;
		this.scraper = scraper;
		this.events = events;
	}

	// shortcut: the page is scraped inside the transaction (holds a DB connection meanwhile), fine for the mock;
	// scrape before opening the transaction when the real browser scraper makes it slow.
	@Override
	@Transactional
	public WatchedItem check(long itemId) {
		WatchedItemEntity item = items.findById(itemId)
				.orElseThrow(() -> new NotFoundException("Item " + itemId + " not found."));
		Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
		try {
			return record(item, scraper.scrape(item.getPlatform(), item.getUrl(), item.getVariant()), now);
		} catch (ScrapeException e) {
			item.setLastCheckedAt(now);
			item.setLastError(e.getMessage());
			return publish(item, previous(itemId), null);
		}
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public WatchedItem record(WatchedItemEntity item, ScrapeResult result, Instant now) {
		long itemId = item.getId();
		Observation previous = previous(itemId);
		ItemAlertStateEntity state = alertStates.findById(itemId).orElseGet(() -> newState(itemId));
		item.setLastCheckedAt(now);

		if (result.listingRemoved()) {
			item.setListingStatus(ListingStatus.REMOVED);
			item.setLastError(LISTING_NOT_FOUND);
			state.setConsecutiveNoPrice(0);
			alertStates.save(state);
			return publish(item, previous, null);
		}

		boolean wasRemoved = item.getListingStatus() == ListingStatus.REMOVED;
		PriceObservationEntity observation = new PriceObservationEntity();
		observation.setItemId(itemId);
		observation.setObservedAt(now);
		observation.setPrice(result.price());
		observation.setInStock(result.inStock());
		observations.save(observation);

		if (result.price() == null) {
			state.setConsecutiveNoPrice(state.getConsecutiveNoPrice() + 1);
			item.setLastError(PRICE_NOT_FOUND);
			// a removed listing only counts as back once a price is found, so it stays REMOVED here
			if (!wasRemoved && state.getConsecutiveNoPrice() >= PARSER_BROKEN_AFTER_NO_PRICE_CHECKS) {
				item.setListingStatus(ListingStatus.PARSER_BROKEN);
			}
		} else {
			state.setConsecutiveNoPrice(0);
			if (wasRemoved) {
				item.setRemovalDismissed(false); // the listing is back
			}
			item.setListingStatus(ListingStatus.ACTIVE);
			item.setCurrentPrice(result.price());
			item.setOriginalPrice(result.originalPrice());
			item.setInStock(result.inStock());
			item.setLastSuccessAt(now);
			item.setLastError(null);
		}
		alertStates.save(state);
		return publish(item, previous, Observation.from(observation));
	}

	private @Nullable Observation previous(long itemId) {
		return observations.findLatest(itemId).map(Observation::from).orElse(null);
	}

	private WatchedItem publish(WatchedItemEntity item, @Nullable Observation previous, @Nullable Observation current) {
		WatchedItem view = WatchedItem.from(items.save(item));
		events.publishEvent(new ItemCheckedEvent(item.getId(), previous, current, view));
		return view;
	}

	private static ItemAlertStateEntity newState(long itemId) {
		ItemAlertStateEntity state = new ItemAlertStateEntity();
		state.setItemId(itemId);
		return state;
	}
}
