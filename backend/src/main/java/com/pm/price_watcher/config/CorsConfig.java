package com.pm.price_watcher.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Lets the configured browser origins (Vite dev server by default) call /api/** cross-origin. */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

	private final PriceWatcherProperties properties;

	public CorsConfig(PriceWatcherProperties properties) {
		this.properties = properties;
	}

	@Override
	public void addCorsMappings(CorsRegistry registry) {
		registry.addMapping("/api/**")
				.allowedOrigins(properties.cors().allowedOrigins().toArray(String[]::new))
				.allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE");
	}
}
