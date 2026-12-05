package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Telegram state singleton; load with TelegramStateEntity.SINGLETON_ID. */
public interface TelegramStateRepository extends JpaRepository<TelegramStateEntity, Short> {
}
