package com.pm.price_watcher.alert;

/** The daily summary message (scheduled at {@code price-watcher.telegram.daily-summary-time} in {@code price-watcher.zone}). */
public interface DailySummaryService {

	/** Today's summary text (today in the configured zone). */
	String build();

	/** Builds the summary and sends it through the {@link Notifier}; a send failure is logged, not thrown. */
	void send();
}
