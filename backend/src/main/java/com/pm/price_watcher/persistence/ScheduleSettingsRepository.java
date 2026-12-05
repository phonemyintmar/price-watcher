package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Schedule settings singleton; load with ScheduleSettingsEntity.SINGLETON_ID. */
public interface ScheduleSettingsRepository extends JpaRepository<ScheduleSettingsEntity, Short> {
}
