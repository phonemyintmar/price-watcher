package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Alert engine state, keyed by item id. */
public interface ItemAlertStateRepository extends JpaRepository<ItemAlertStateEntity, Long> {
}
