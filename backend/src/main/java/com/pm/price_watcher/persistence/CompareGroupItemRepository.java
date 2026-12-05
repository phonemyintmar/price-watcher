package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/** Compare group membership (rows are deleted with their group or item by the DB cascade). */
public interface CompareGroupItemRepository extends JpaRepository<CompareGroupItemEntity, CompareGroupItemEntity.Key> {

	/** Every membership, by group and then group order. */
	@Query(value = "SELECT * FROM compare_group_item ORDER BY group_id, position", nativeQuery = true)
	List<CompareGroupItemEntity> findAllOrdered();

	/** Removes all members of the group (before saving its new member list). */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "DELETE FROM compare_group_item WHERE group_id = :groupId", nativeQuery = true)
	void deleteByGroup(long groupId);
}
