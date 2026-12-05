package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Compare group membership (rows are deleted with their group or item by the DB cascade). */
public interface CompareGroupItemRepository extends JpaRepository<CompareGroupItemEntity, CompareGroupItemEntity.Key> {
}
