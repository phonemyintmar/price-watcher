package com.pm.price_watcher.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Telegram long-poll state singleton (row id = SINGLETON_ID, seeded by schema.sql). */
@Entity
@Table(name = "telegram_state")
@Getter
@Setter
@NoArgsConstructor
public class TelegramStateEntity {

	public static final short SINGLETON_ID = 1;

	@Id
	private Short id;

	/** Highest Telegram update_id already handled; the next poll asks for offset + 1. */
	private long lastUpdateId;
}
