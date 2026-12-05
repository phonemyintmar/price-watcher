package com.pm.price_watcher.web;

import com.pm.price_watcher.deal.DealAssessment;
import com.pm.price_watcher.deal.DealService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** "Is this a real deal?" verdicts, per item and for the whole watchlist (docs/API.md). */
@RestController
public class DealController {

	private final DealService deals;

	public DealController(DealService deals) {
		this.deals = deals;
	}

	@GetMapping("/api/items/{id}/deal")
	public DealAssessment deal(@PathVariable String id) {
		return deals.assess(id);
	}

	/** Exactly one assessment per watched item. */
	@GetMapping("/api/deals")
	public List<DealAssessment> deals() {
		return deals.assessAll();
	}
}
