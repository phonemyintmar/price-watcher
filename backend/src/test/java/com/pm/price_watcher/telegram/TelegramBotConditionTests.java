package com.pm.price_watcher.telegram;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/** The bot (Telegram beans) only with a real-looking token and enabled; otherwise the "off" beans (logging notifier). */
class TelegramBotConditionTests {

	private static final String REAL = "123456789:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsawQ";

	private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Beans.class);

	@Test
	void recognisesRealTokens() {
		assertThat(TelegramBotCondition.isRealToken(REAL)).isTrue();
		assertThat(TelegramBotCondition.isRealToken(" " + REAL + " ")).isTrue();
		assertThat(TelegramBotCondition.isRealToken(null)).isFalse();
		assertThat(TelegramBotCondition.isRealToken("")).isFalse();
		assertThat(TelegramBotCondition.isRealToken("PASTE_YOUR_BOTFATHER_TOKEN_HERE")).isFalse();
		assertThat(TelegramBotCondition.isRealToken("123:short")).isFalse();
	}

	@Test
	void botOnlyWithRealTokenAndEnabled() {
		runner.run(ctx -> assertThat(ctx).hasBean("off").doesNotHaveBean("on"));
		runner.withPropertyValues("price-watcher.telegram.token=PASTE_YOUR_BOTFATHER_TOKEN_HERE")
				.run(ctx -> assertThat(ctx).hasBean("off").doesNotHaveBean("on"));
		runner.withPropertyValues("price-watcher.telegram.token=" + REAL)
				.run(ctx -> assertThat(ctx).hasBean("on").doesNotHaveBean("off"));
		runner.withPropertyValues("price-watcher.telegram.token=" + REAL, "price-watcher.telegram.enabled=false")
				.run(ctx -> assertThat(ctx).hasBean("off").doesNotHaveBean("on"));
	}

	@Configuration
	static class Beans {

		@Bean
		@Conditional(TelegramBotCondition.class)
		String on() {
			return "on";
		}

		@Bean
		@Conditional(TelegramBotCondition.Off.class)
		String off() {
			return "off";
		}
	}
}
