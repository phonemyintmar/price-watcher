package com.pm.price_watcher.alert;

import com.pm.price_watcher.config.PriceWatcherProperties;
import com.pm.price_watcher.item.ItemService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class DailySummaryServiceImpl implements DailySummaryService {

	private static final Logger log = LoggerFactory.getLogger(DailySummaryServiceImpl.class);

	private final ItemService items;
	private final Notifier notifier;
	private final PriceWatcherProperties properties;

	public DailySummaryServiceImpl(ItemService items, Notifier notifier, PriceWatcherProperties properties) {
		this.items = items;
		this.notifier = notifier;
		this.properties = properties;
	}

	@Override
	public String build() {
		return DailySummary.format(LocalDate.now(properties.zone()), items.listWithLowestSeen(), items.healthAll());
	}

	@Override
	public void send() {
		try {
			notifier.send(build());
		} catch (RuntimeException e) {
			log.error("Could not send the daily summary", e);
		}
	}
}
