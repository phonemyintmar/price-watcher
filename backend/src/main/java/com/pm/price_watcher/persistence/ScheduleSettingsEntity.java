package com.pm.price_watcher.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Check schedule singleton (row id = SINGLETON_ID, seeded by schema.sql). */
@Entity
@Table(name = "schedule_settings")
@Getter
@Setter
@NoArgsConstructor
public class ScheduleSettingsEntity {

	public static final short SINGLETON_ID = 1;

	@Id
	private Short id;

	private double intervalHours;

	private int jitterSecondsMin;

	private int jitterSecondsMax;

	private boolean saleMode;

	private Instant saleModeUntil;
}
