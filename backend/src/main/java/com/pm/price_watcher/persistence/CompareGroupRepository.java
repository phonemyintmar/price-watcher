package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/** Compare groups. */
public interface CompareGroupRepository extends JpaRepository<CompareGroupEntity, Long> {

	/** Every group, oldest first. */
	@Query(value = "SELECT * FROM compare_group ORDER BY id", nativeQuery = true)
	List<CompareGroupEntity> findAllOrdered();
}
