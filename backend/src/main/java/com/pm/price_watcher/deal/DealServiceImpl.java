package com.pm.price_watcher.deal;

import com.pm.price_watcher.item.ItemService;
import com.pm.price_watcher.item.PricePoint;
import com.pm.price_watcher.item.WatchedItem;
import com.pm.price_watcher.persistence.PriceObservationEntity;
import com.pm.price_watcher.persistence.PriceObservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DealServiceImpl implements DealService {

	private final ItemService items;
	private final PriceObservationRepository observations;

	public DealServiceImpl(ItemService items, PriceObservationRepository observations) {
		this.items = items;
		this.observations = observations;
	}

	@Override
	@Transactional(readOnly = true)
	public DealAssessment assess(String itemId) {
		WatchedItem item = items.get(itemId);
		return DealAssessor.assess(item, items.history(itemId, null, null), Instant.now());
	}

	@Override
	@Transactional(readOnly = true)
	public List<DealAssessment> assessAll() {
		// whole history of every item in one query instead of one per item
		Map<Long, List<PricePoint>> histories = observations.findAllPriced().stream().collect(Collectors.groupingBy(
				PriceObservationEntity::getItemId, Collectors.mapping(PricePoint::from, Collectors.toList())));
		Instant now = Instant.now();
		return items.list().stream()
				.map(item -> DealAssessor.assess(item, histories.getOrDefault(Long.parseLong(item.id()), List.of()), now))
				.toList();
	}
}
