package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Alert rules (rows are deleted with their item by the DB cascade). */
public interface AlertRuleRepository extends JpaRepository<AlertRuleEntity, Long> {
}
