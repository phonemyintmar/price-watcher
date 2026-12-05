package com.pm.price_watcher.telegram;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.util.regex.Pattern;

/**
 * Whether the Telegram bot runs: {@code price-watcher.telegram.enabled} (default true) and a token shaped like a
 * BotFather token ({@code <bot id>:<secret>}). A blank or placeholder token keeps the bot off, so the app never calls
 * Telegram without a real token. Tests set {@code enabled: false} so a real token in the local profile is never used.
 */
public class TelegramBotCondition extends SpringBootCondition {

	/** BotFather tokens look like "123456789:AAH...35 chars". */
	private static final Pattern TOKEN = Pattern.compile("\\d+:[A-Za-z0-9_-]{30,}");

	/** True when the token looks like a real BotFather token (not blank, not a placeholder). */
	public static boolean isRealToken(@Nullable String token) {
		return token != null && TOKEN.matcher(token.strip()).matches();
	}

	@Override
	public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
		boolean enabled = context.getEnvironment().getProperty("price-watcher.telegram.enabled", Boolean.class, true);
		boolean realToken = isRealToken(context.getEnvironment().getProperty("price-watcher.telegram.token"));
		return enabled && realToken
				? ConditionOutcome.match("Telegram bot enabled with a token")
				: ConditionOutcome.noMatch("Telegram bot off (enabled=" + enabled + ", real token=" + realToken + ")");
	}

	/** The opposite: the bot is off (blank/placeholder token or disabled). */
	public static class Off extends SpringBootCondition {

		@Override
		public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
			ConditionOutcome on = new TelegramBotCondition().getMatchOutcome(context, metadata);
			return new ConditionOutcome(!on.isMatch(), on.getConditionMessage());
		}
	}
}
