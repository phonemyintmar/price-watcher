package com.pm.price_watcher.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/**
 * App settings under {@code price-watcher.*}. Defaults live in application.yaml; secrets (Telegram token)
 * in the local profile.
 *
 * @param zone     time zone of the daily summary (deal daily closes use a fixed UTC+7, like the frontend)
 * @param cors     cross-origin access to /api/**
 * @param telegram Telegram bot settings
 */
@Validated
@ConfigurationProperties("price-watcher")
public record PriceWatcherProperties(@NotNull ZoneId zone, @NotNull @Valid Cors cors, @NotNull @Valid Telegram telegram) {

	/** @param allowedOrigins browser origins allowed to call /api/** cross-origin */
	public record Cors(@NotNull List<String> allowedOrigins) {
	}

	/**
	 * @param token            bot token; blank disables the bot
	 * @param allowedChatIds   chats allowed to use the bot; alerts go to all of them
	 * @param dailySummaryTime local time (in {@link #zone}) of the daily summary message
	 */
	public record Telegram(String token, @NotNull List<Long> allowedChatIds, @NotNull LocalTime dailySummaryTime) {
	}
}
