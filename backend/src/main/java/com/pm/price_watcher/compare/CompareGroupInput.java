package com.pm.price_watcher.compare;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** Body of POST/PUT /api/compare-groups (contract type CompareGroupInput). Link/unlink = send the full new itemIds. */
public record CompareGroupInput(@Nullable String name, @Nullable List<String> itemIds) {
}
