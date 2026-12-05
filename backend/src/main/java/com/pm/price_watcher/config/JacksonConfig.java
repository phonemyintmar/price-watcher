package com.pm.price_watcher.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;

import java.math.BigDecimal;

/**
 * JSON wire format (docs/API.md). Jackson 3 defaults already give the rest of the contract: Instants as ISO-8601
 * strings, enums by name, nulls written (not omitted). Ids are strings in the DTOs themselves.
 */
@Configuration
public class JacksonConfig {

	/** Money as a plain JSON number without trailing zeros (1290, 89.5), whether it came from the DB (scale 2) or not. */
	@Bean
	JacksonModule plainBigDecimalModule() {
		return new SimpleModule("plain-big-decimal").addSerializer(BigDecimal.class, new StdSerializer<>(BigDecimal.class) {
			@Override
			public void serialize(BigDecimal value, JsonGenerator gen, SerializationContext context) {
				gen.writeNumber(value.stripTrailingZeros().toPlainString());
			}
		});
	}
}
