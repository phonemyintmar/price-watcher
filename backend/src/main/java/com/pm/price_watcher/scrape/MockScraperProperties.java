package com.pm.price_watcher.scrape;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Knobs of {@link MockProductScraper} ({@code price-watcher.mock-scraper.*}), so alert rules can be exercised.
 *
 * @param outOfStockProbability chance (0..1) that a visit finds the item sold out
 * @param noPriceProbability    chance (0..1) that a visit finds no price (simulated parser failure)
 * @param maxStepPercent        largest price move per visit, in percent of the current mock price
 */
@Validated
@ConfigurationProperties("price-watcher.mock-scraper")
public record MockScraperProperties(
		@DecimalMin("0") @DecimalMax("1") double outOfStockProbability,
		@DecimalMin("0") @DecimalMax("1") double noPriceProbability,
		@DecimalMin("0") @DecimalMax("50") double maxStepPercent) {
}
