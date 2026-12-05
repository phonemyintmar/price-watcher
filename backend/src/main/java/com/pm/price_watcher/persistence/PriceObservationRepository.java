package com.pm.price_watcher.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Price history rows (rows are deleted with their item by the DB cascade). */
public interface PriceObservationRepository extends JpaRepository<PriceObservationEntity, Long> {

	/** The item's most recent observation (with or without a price). */
	@Query(value = "SELECT * FROM price_observation WHERE item_id = :itemId ORDER BY observed_at DESC, id DESC LIMIT 1",
			nativeQuery = true)
	Optional<PriceObservationEntity> findLatest(long itemId);

	/** Observations with a price in [from, to] (both inclusive), oldest first: the history API's price points. */
	@Query(value = """
			SELECT * FROM price_observation
			WHERE item_id = :itemId AND price IS NOT NULL AND observed_at >= :from AND observed_at <= :to
			ORDER BY observed_at, id""", nativeQuery = true)
	List<PriceObservationEntity> findPricedBetween(long itemId, Instant from, Instant to);

	/** Per item, its lowest in-stock price ever; on a tie the most recent occurrence (same rule as the all-time low). */
	@Query(value = """
			SELECT DISTINCT ON (item_id) * FROM price_observation
			WHERE price IS NOT NULL AND in_stock
			ORDER BY item_id, price, observed_at DESC, id DESC""", nativeQuery = true)
	List<PriceObservationEntity> findLowestInStockPerItem();

	/** Every observation with a price, per item oldest first (the history of all items at once). */
	@Query(value = "SELECT * FROM price_observation WHERE price IS NOT NULL ORDER BY item_id, observed_at, id",
			nativeQuery = true)
	List<PriceObservationEntity> findAllPriced();
}
