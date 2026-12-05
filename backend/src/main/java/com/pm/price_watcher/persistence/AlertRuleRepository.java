package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/** Alert rules (rows are deleted with their item by the DB cascade). */
public interface AlertRuleRepository extends JpaRepository<AlertRuleEntity, Long> {

	/** The item's rules in saved order. */
	@Query(value = "SELECT * FROM alert_rule WHERE item_id = :itemId ORDER BY position", nativeQuery = true)
	List<AlertRuleEntity> findByItem(long itemId);

	/** Removes all of the item's rules (before saving a replacement list; positions are unique per item). */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "DELETE FROM alert_rule WHERE item_id = :itemId", nativeQuery = true)
	void deleteByItem(long itemId);
}
