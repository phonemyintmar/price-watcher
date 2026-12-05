package com.pm.price_watcher.alert;

import com.pm.price_watcher.item.ItemCheckedEvent;

/**
 * The alert engine: evaluates an item's rules after every check, stores the new alert state with the check and sends
 * the resulting message through the {@link Notifier} after the check commits.
 */
public interface AlertService {

	/** Called for every {@link ItemCheckedEvent}, inside the check's transaction. */
	void onItemChecked(ItemCheckedEvent event);
}
