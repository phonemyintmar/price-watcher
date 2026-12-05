package com.pm.price_watcher.persistence;

import com.pm.price_watcher.domain.AlertRuleKind;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Round-trips every entity through the real schema. Runs against the local db; each test rolls back. */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class PersistenceMappingTests {

	@Autowired WatchedItemRepository items;
	@Autowired PriceObservationRepository observations;
	@Autowired AlertRuleRepository rules;
	@Autowired ItemAlertStateRepository alertStates;
	@Autowired CompareGroupRepository groups;
	@Autowired CompareGroupItemRepository groupItems;
	@Autowired PlatformSessionRepository sessions;
	@Autowired ScheduleSettingsRepository schedule;
	@Autowired TelegramStateRepository telegram;

	@Test
	void savesItemWithChildRows() {
		WatchedItemEntity item = items.saveAndFlush(item("https://www.lazada.co.th/products/test-mapping.html", null));
		assertThat(item.getId()).isNotNull();

		PriceObservationEntity noPrice = new PriceObservationEntity();
		noPrice.setItemId(item.getId());
		noPrice.setObservedAt(Instant.now());
		noPrice.setInStock(true);
		observations.saveAndFlush(noPrice);

		AlertRuleEntity rule = new AlertRuleEntity();
		rule.setItemId(item.getId());
		rule.setPosition(0);
		rule.setKind(AlertRuleKind.PERCENT_DROP);
		rule.setEnabled(true);
		rule.setPercent(12.5);
		rules.saveAndFlush(rule);

		ItemAlertStateEntity state = new ItemAlertStateEntity();
		state.setItemId(item.getId());
		state.setLastAlertedAllTimeLow(new BigDecimal("899.50"));
		alertStates.saveAndFlush(state);

		WatchedItemEntity other = items.saveAndFlush(item("https://th.shein.com/skirt-p-1.html", "M"));
		CompareGroupEntity group = new CompareGroupEntity();
		group.setName("Test group");
		groups.saveAndFlush(group);
		groupItems.saveAndFlush(new CompareGroupItemEntity(group.getId(), item.getId(), 0));
		groupItems.saveAndFlush(new CompareGroupItemEntity(group.getId(), other.getId(), 1));

		assertThat(rules.findById(rule.getId())).get().extracting(AlertRuleEntity::getPercent).isEqualTo(12.5);
		assertThat(groupItems.count()).isGreaterThanOrEqualTo(2);
	}

	@Test
	void rejectsDuplicateUrlAndVariantEvenWhenVariantIsNull() {
		items.saveAndFlush(item("https://shopee.co.th/dup-test", null));
		assertThatThrownBy(() -> items.saveAndFlush(item("https://shopee.co.th/dup-test", null)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void schemaSeedsSingletonsAndSessions() {
		assertThat(sessions.findAll()).hasSize(Platform.values().length);
		assertThat(sessions.findById(Platform.SHEIN)).get().extracting(PlatformSessionEntity::getStatus).isNotNull();
		assertThat(schedule.findById(ScheduleSettingsEntity.SINGLETON_ID)).isPresent();
		assertThat(telegram.findById(TelegramStateEntity.SINGLETON_ID)).isPresent();
	}

	private static WatchedItemEntity item(String url, String variant) {
		WatchedItemEntity item = new WatchedItemEntity();
		item.setPlatform(variant == null ? Platform.LAZADA : Platform.SHEIN);
		item.setUrl(url);
		item.setVariant(variant);
		item.setTitle("Test item");
		item.setCategory(variant == null ? ItemCategory.ELECTRONICS : ItemCategory.CLOTHING);
		item.setCurrentPrice(new BigDecimal("1290.00"));
		item.setCreatedAt(Instant.now());
		return item;
	}
}
