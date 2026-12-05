package com.pm.price_watcher.item;

import com.pm.price_watcher.domain.HealthStatus;

import java.util.List;

/** Health of one item with the full item embedded (contract type ItemHealth); reasons are worst first. */
public record ItemHealth(WatchedItem item, HealthStatus status, List<String> reasons) {
}
