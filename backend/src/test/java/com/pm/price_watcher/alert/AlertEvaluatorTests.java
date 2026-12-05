package com.pm.price_watcher.alert;

import com.pm.price_watcher.alert.Alert.Type;
import com.pm.price_watcher.alert.AlertEvaluator.Evaluation;
import com.pm.price_watcher.domain.AlertRuleKind;
import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.ListingStatus;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.item.ItemCheckedEvent.Observation;
import com.pm.price_watcher.item.WatchedItem;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Every rule, its transition/dedup and re-arm behaviour, silencing and the scraper-broken streak. */
class AlertEvaluatorTests {

	private static final Instant NOW = Instant.parse("2026-12-05T05:00:00Z");
	private static final AlertRule TARGET = rule(AlertRuleKind.AT_OR_BELOW_TARGET);
	private static final AlertRule ATL = rule(AlertRuleKind.ALL_TIME_LOW);
	private static final AlertRule STOCK = rule(AlertRuleKind.BACK_IN_STOCK);
	private static final AlertRule INCREASE = rule(AlertRuleKind.PRICE_INCREASE);

	/** Feeds checks through the evaluator like the pipeline + AlertService do, keeping the state between them. */
	private static final class Item {
		List<AlertRule> rules;
		@Nullable BigDecimal target;
		boolean silenced;
		AlertState state = AlertState.INITIAL;
		ListingStatus status = ListingStatus.ACTIVE;

		Item(AlertRule... rules) {
			this.rules = List.of(rules);
		}

		Item target(String target) {
			this.target = new BigDecimal(target);
			return this;
		}

		List<Type> price(String price) {
			return check(new Observation(NOW, new BigDecimal(price), true));
		}

		List<Type> soldOut(String price) {
			return check(new Observation(NOW, new BigDecimal(price), false));
		}

		/** Page loaded without a price: the pipeline bumps the streak and marks PARSER_BROKEN from the 2nd. */
		List<Type> noPrice() {
			state = withStreak(state.consecutiveNoPrice() + 1);
			if (state.consecutiveNoPrice() >= 2 && status != ListingStatus.REMOVED) {
				status = ListingStatus.PARSER_BROKEN;
			}
			return check(new Observation(NOW, null, true));
		}

		/** Listing removed: nothing recorded, streak reset. */
		List<Type> removed() {
			state = withStreak(0);
			status = ListingStatus.REMOVED;
			return evaluate(null);
		}

		/** Page could not be fetched: nothing recorded, streak and status unchanged. */
		List<Type> fetchFailed() {
			return evaluate(null);
		}

		private List<Type> check(Observation o) {
			if (o.price() != null) {
				state = withStreak(0);
				status = ListingStatus.ACTIVE;
			}
			return evaluate(o);
		}

		private List<Type> evaluate(@Nullable Observation o) {
			Evaluation e = AlertEvaluator.evaluate(view(), rules, state, o, silenced);
			state = e.state();
			return e.alerts().stream().map(Alert::type).toList();
		}

		private AlertState withStreak(int streak) {
			return new AlertState(state.targetConditionActive(), state.lowestSeen(), state.lastInStock(),
					state.lastObservedPrice(), streak, state.scraperBrokenAlerted());
		}

		private WatchedItem view() {
			return new WatchedItem("7", Platform.LAZADA, "https://www.lazada.co.th/products/x-i1.html", "X", null, null,
					ItemCategory.OTHER, null, null, null, target, true, status, false, "", null, null, null, null, false, NOW);
		}
	}

	@Test
	void targetFiresOnCrossingIntoTargetAndReArmsAbove() {
		Item item = new Item(TARGET).target("100");
		assertThat(item.price("120")).isEmpty();
		assertThat(item.price("100")).containsExactly(Type.AT_OR_BELOW_TARGET); // <= is inclusive
		assertThat(item.price("90")).isEmpty(); // still below: no repeat
		assertThat(item.price("100")).isEmpty();
		assertThat(item.price("100.01")).isEmpty(); // above: re-armed
		assertThat(item.price("99")).containsExactly(Type.AT_OR_BELOW_TARGET);
	}

	@Test
	void targetCanFireOnTheFirstCheckAndNeedsATarget() {
		assertThat(new Item(TARGET).target("100").price("80")).containsExactly(Type.AT_OR_BELOW_TARGET);
		assertThat(new Item(TARGET).price("1")).isEmpty(); // no target: never fires
	}

	@Test
	void targetIgnoresSoldOutPricesAndReArmsWhileSoldOut() {
		Item item = new Item(TARGET).target("100");
		assertThat(item.soldOut("80")).isEmpty();
		assertThat(item.price("80")).containsExactly(Type.AT_OR_BELOW_TARGET); // buyable at target now
		assertThat(item.soldOut("80")).isEmpty();
		assertThat(item.price("80")).containsExactly(Type.AT_OR_BELOW_TARGET);
	}

	@Test
	void noPriceAndFailedChecksKeepTheTargetState() {
		Item item = new Item(TARGET).target("100");
		assertThat(item.price("90")).containsExactly(Type.AT_OR_BELOW_TARGET);
		assertThat(item.noPrice()).isEmpty();
		assertThat(item.fetchFailed()).isEmpty();
		assertThat(item.price("90")).isEmpty(); // was below before the gap: no repeat
	}

	@Test
	void allTimeLowNeverFiresOnTheFirstObservationThenOnlyOnAStrictlyNewLow() {
		Item item = new Item(ATL);
		assertThat(item.price("100")).isEmpty(); // first ever
		assertThat(item.price("100")).isEmpty(); // equal is not lower
		assertThat(item.price("120")).isEmpty();
		assertThat(item.price("99.99")).containsExactly(Type.ALL_TIME_LOW);
		assertThat(item.price("99.99")).isEmpty();
		assertThat(item.price("150")).isEmpty();
		assertThat(item.price("99.98")).containsExactly(Type.ALL_TIME_LOW);
		assertThat(item.state.lowestSeen()).isEqualByComparingTo("99.98");
	}

	@Test
	void allTimeLowCountsInStockPricesOnly() {
		Item item = new Item(ATL);
		assertThat(item.soldOut("50")).isEmpty(); // sold-out prices are not "seen" lows (like the app's ATL)
		assertThat(item.state.lowestSeen()).isNull();
		assertThat(item.price("100")).isEmpty(); // first in-stock price is the baseline
		assertThat(item.soldOut("60")).isEmpty();
		assertThat(item.price("90")).containsExactly(Type.ALL_TIME_LOW);
	}

	@Test
	void backInStockFiresOncePerSoldOutToInStockTransition() {
		Item item = new Item(STOCK);
		assertThat(item.price("100")).isEmpty(); // first check in stock: nothing to come back from
		assertThat(item.soldOut("100")).isEmpty();
		assertThat(item.soldOut("100")).isEmpty();
		assertThat(item.noPrice()).isEmpty(); // a no-price row's stock flag is ignored
		assertThat(item.price("100")).containsExactly(Type.BACK_IN_STOCK);
		assertThat(item.price("100")).isEmpty();
		assertThat(item.soldOut("100")).isEmpty();
		assertThat(item.price("100")).containsExactly(Type.BACK_IN_STOCK);
	}

	@Test
	void backInStockFiresWhenTheFirstCheckWasSoldOut() {
		Item item = new Item(STOCK);
		assertThat(item.soldOut("100")).isEmpty();
		assertThat(item.price("100")).containsExactly(Type.BACK_IN_STOCK);
	}

	@Test
	void percentDropComparesWithThePreviousPricedCheck() {
		Item item = new Item(percentDrop(10));
		assertThat(item.price("100")).isEmpty(); // no previous price
		assertThat(item.price("90.01")).isEmpty(); // 9.99 %
		assertThat(item.price("81.00")).containsExactly(Type.PERCENT_DROP); // 90.01 * 0.9 = 81.009
		assertThat(item.price("72.90")).containsExactly(Type.PERCENT_DROP); // exactly 10 % below 81.00 (inclusive)
		assertThat(item.price("72.90")).isEmpty(); // vs the previous check, not the first one
		assertThat(item.noPrice()).isEmpty();
		assertThat(item.price("65.61")).containsExactly(Type.PERCENT_DROP); // a no-price check keeps the baseline 72.90
	}

	@Test
	void percentDropBoundaryIsInclusiveAndSeveralRulesFireIndependently() {
		Item item = new Item(percentDrop(10), percentDrop(25), percentDrop(12.5));
		item.price("200");
		Evaluation e = AlertEvaluator.evaluate(item.view(), item.rules, item.state,
				new Observation(NOW, new BigDecimal("175"), true), false); // exactly 12.5 % below
		assertThat(e.alerts()).containsExactly(new Alert(Type.PERCENT_DROP, 10.0), new Alert(Type.PERCENT_DROP, 12.5));
	}

	@Test
	void priceIncreaseFiresOnEveryRiseOverThePreviousCheck() {
		Item item = new Item(INCREASE);
		assertThat(item.price("100")).isEmpty();
		assertThat(item.price("100")).isEmpty();
		assertThat(item.price("100.01")).containsExactly(Type.PRICE_INCREASE);
		assertThat(item.price("101")).containsExactly(Type.PRICE_INCREASE);
		assertThat(item.price("90")).isEmpty();
	}

	@Test
	void soldOutPricesNeverFireDropOrIncreaseButBecomeTheBaseline() {
		Item item = new Item(percentDrop(10), INCREASE);
		item.price("100");
		assertThat(item.soldOut("50")).isEmpty();
		assertThat(item.soldOut("200")).isEmpty();
		assertThat(item.price("210")).containsExactly(Type.PRICE_INCREASE); // vs 200, the previous check
	}

	@Test
	void disabledRulesNeverFireButStateStillAdvances() {
		Item item = new Item(disabled(AlertRuleKind.AT_OR_BELOW_TARGET), disabled(AlertRuleKind.ALL_TIME_LOW),
				disabled(AlertRuleKind.BACK_IN_STOCK), new AlertRule(AlertRuleKind.PERCENT_DROP, false, 10.0),
				disabled(AlertRuleKind.PRICE_INCREASE)).target("100");
		assertThat(item.price("200")).isEmpty();
		assertThat(item.soldOut("200")).isEmpty();
		assertThat(item.price("50")).isEmpty();
		assertThat(item.price("300")).isEmpty();
		assertThat(item.price("40")).isEmpty();
		assertThat(item.state.targetConditionActive()).isTrue();
		assertThat(item.state.lowestSeen()).isEqualByComparingTo("40");
	}

	@Test
	void allRulesTogetherInRuleOrderAndDuplicatesCollapse() {
		Item item = new Item(STOCK, TARGET, ATL, percentDrop(10), TARGET, INCREASE).target("100");
		item.price("200");
		item.soldOut("150");
		assertThat(item.price("90")).containsExactly(Type.BACK_IN_STOCK, Type.AT_OR_BELOW_TARGET, Type.ALL_TIME_LOW,
				Type.PERCENT_DROP);
	}

	@Test
	void silencedItemsGetNoRuleAlertsAndDoNotReplayThemLater() {
		Item item = new Item(TARGET, ATL, STOCK, percentDrop(10), INCREASE).target("100");
		item.price("200");
		item.silenced = true;
		assertThat(item.soldOut("150")).isEmpty();
		assertThat(item.price("90")).isEmpty(); // would be back in stock + target + ATL + drop
		item.silenced = false;
		assertThat(item.price("90")).isEmpty(); // nothing replayed after unmuting
		assertThat(item.price("80")).containsExactly(Type.ALL_TIME_LOW, Type.PERCENT_DROP); // new transitions fire
	}

	@Test
	void scraperBrokenFiresOncePerStreakOfTwoNoPriceChecks() {
		Item item = new Item();
		item.price("100");
		assertThat(item.noPrice()).isEmpty();
		assertThat(item.noPrice()).containsExactly(Type.SCRAPER_BROKEN);
		assertThat(item.noPrice()).isEmpty();
		assertThat(item.fetchFailed()).isEmpty(); // still broken, still once
		assertThat(item.noPrice()).isEmpty();
		assertThat(item.price("100")).isEmpty(); // streak over: re-armed
		assertThat(item.noPrice()).isEmpty();
		assertThat(item.noPrice()).containsExactly(Type.SCRAPER_BROKEN);
	}

	@Test
	void scraperBrokenIsNotSilencedAndRearmsAfterARemovedListing() {
		Item item = new Item(TARGET).target("100");
		item.silenced = true;
		item.noPrice();
		assertThat(item.noPrice()).containsExactly(Type.SCRAPER_BROKEN);
		assertThat(item.removed()).isEmpty(); // streak reset by the pipeline
		assertThat(item.state.scraperBrokenAlerted()).isFalse();
		assertThat(item.noPrice()).isEmpty();
		assertThat(item.noPrice()).isEmpty(); // a removed listing stays REMOVED, never PARSER_BROKEN
	}

	@Test
	void firstCheckWithoutAPriceAlertsNothingAndKeepsPriceStateEmpty() {
		Item item = new Item(TARGET, ATL, STOCK, percentDrop(10), INCREASE).target("100");
		assertThat(item.noPrice()).isEmpty();
		assertThat(item.state).isEqualTo(new AlertState(false, null, null, null, 1, false));
		assertThat(item.price("120")).isEmpty(); // first price: baseline only
		assertThat(item.state).isEqualTo(new AlertState(false, new BigDecimal("120"), true, new BigDecimal("120"), 0, false));
	}

	private static AlertRule rule(AlertRuleKind kind) {
		return new AlertRule(kind, true, null);
	}

	private static AlertRule disabled(AlertRuleKind kind) {
		return new AlertRule(kind, false, null);
	}

	private static AlertRule percentDrop(double percent) {
		return new AlertRule(AlertRuleKind.PERCENT_DROP, true, percent);
	}
}
