package com.pm.price_watcher.compare;

import java.util.List;

/**
 * Compare groups of watched items. Unknown group id: NotFoundException "Compare group {id} not found.". Input
 * validation follows the frontend mock: name trimmed and required (400), item ids de-duplicated, unknown item 404
 * "Item {id} not found.", then compareGroupProblem (400).
 */
public interface CompareGroupService {

	String NAME_REQUIRED = "Give the compare group a name.";
	int MIN_ITEMS = 2;
	String TOO_FEW_ITEMS = "A compare group needs at least " + MIN_ITEMS + " different items.";
	String SHEIN_CLOTHING_ONLY = "Shein items can only be compared with other clothing items.";

	/** Every group, oldest first, with its cheapest offer. */
	List<CompareGroupView> list();

	CompareGroupView create(CompareGroupInput input);

	/** Replaces the group's name and members. */
	CompareGroupView update(String id, CompareGroupInput input);

	void delete(String id);
}
