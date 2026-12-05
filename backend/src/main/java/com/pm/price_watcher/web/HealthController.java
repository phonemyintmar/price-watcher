package com.pm.price_watcher.web;

import com.pm.price_watcher.item.ItemHealth;
import com.pm.price_watcher.item.ItemService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Health of every item (OK ones included; the client filters and counts needsAttention). */
@RestController
public class HealthController {

	private final ItemService items;

	public HealthController(ItemService items) {
		this.items = items;
	}

	@GetMapping("/api/health")
	public List<ItemHealth> list() {
		return items.healthAll();
	}
}
