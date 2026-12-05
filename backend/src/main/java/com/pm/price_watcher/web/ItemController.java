package com.pm.price_watcher.web;

import com.pm.price_watcher.item.ItemHealth;
import com.pm.price_watcher.item.ItemService;
import com.pm.price_watcher.item.ItemUpdate;
import com.pm.price_watcher.item.NewItem;
import com.pm.price_watcher.item.PricePoint;
import com.pm.price_watcher.item.UrlPreview;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;

/** Watched items: CRUD, link preview, history, health, manual checks, snooze and mute (docs/API.md). */
@RestController
@RequestMapping("/api/items")
public class ItemController {

	private final ItemService items;

	public ItemController(ItemService items) {
		this.items = items;
	}

	@GetMapping
	public List<WatchedItem> list() {
		return items.list();
	}

	@PostMapping
	public WatchedItem add(@RequestBody NewItem input) {
		return items.add(input);
	}

	@PostMapping("/preview")
	public UrlPreview preview(@RequestBody PreviewRequest request) {
		return items.preview(request.url());
	}

	@PostMapping("/check")
	public List<ItemHealth> checkAll() {
		return items.checkAll();
	}

	@GetMapping("/{id}")
	public WatchedItem get(@PathVariable String id) {
		return items.get(id);
	}

	@PatchMapping("/{id}")
	public WatchedItem update(@PathVariable String id, @RequestBody ItemUpdate update) {
		return items.update(id, update);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable String id) {
		items.delete(id);
	}

	/** from/to are ISO instants, both inclusive and optional. */
	@GetMapping("/{id}/history")
	public List<PricePoint> history(@PathVariable String id, @RequestParam(required = false) @Nullable Instant from,
			@RequestParam(required = false) @Nullable Instant to) {
		return items.history(id, from, to);
	}

	@GetMapping("/{id}/health")
	public ItemHealth health(@PathVariable String id) {
		return items.health(id);
	}

	@PostMapping("/{id}/check")
	public ItemHealth check(@PathVariable String id) {
		return items.check(id);
	}

	@PostMapping("/{id}/keep")
	public WatchedItem keep(@PathVariable String id) {
		return items.keep(id);
	}

	@PostMapping("/{id}/snooze")
	public WatchedItem snooze(@PathVariable String id, @RequestBody JsonNode body) {
		JsonNode days = body.get("days");
		return items.snooze(id, days != null && days.isNumber() ? days.doubleValue() : null);
	}

	@PostMapping("/{id}/mute")
	public WatchedItem mute(@PathVariable String id) {
		return items.mute(id);
	}

	/** Clears the mute and any snooze. */
	@PostMapping("/{id}/unmute")
	public WatchedItem unmute(@PathVariable String id) {
		return items.unmute(id);
	}

	/** Body of POST /api/items/preview. */
	public record PreviewRequest(@Nullable String url) {
	}
}
