package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/** Watched items. Add native queries here as features need them. */
public interface WatchedItemRepository extends JpaRepository<WatchedItemEntity, Long> {

	/** Every item, oldest first. */
	@Query(value = "SELECT * FROM watched_item ORDER BY id", nativeQuery = true)
	List<WatchedItemEntity> findAllOrdered();

	@Query(value = "SELECT id FROM watched_item ORDER BY id", nativeQuery = true)
	List<Long> findAllIds();

	/** Same canonical url and variant already watched; pass "" for no variant (avoids binding a typeless null). */
	@Query(value = "SELECT EXISTS (SELECT 1 FROM watched_item WHERE url = :url AND COALESCE(variant, '') = :variant)",
			nativeQuery = true)
	boolean isWatched(String url, String variant);
}
