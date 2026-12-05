package com.pm.price_watcher.deal;

import java.util.List;

/** Deal verdicts of watched items (see {@link DealAssessor}). Unknown id: NotFoundException "Item {id} not found.". */
public interface DealService {

	DealAssessment assess(String itemId);

	/** One assessment per watched item, oldest item first. */
	List<DealAssessment> assessAll();
}
