package com.pm.price_watcher.alert;

import com.pm.price_watcher.alert.AlertEvaluator.Evaluation;
import com.pm.price_watcher.item.ItemCheckedEvent;
import com.pm.price_watcher.persistence.ItemAlertStateEntity;
import com.pm.price_watcher.persistence.ItemAlertStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;

@Service
public class AlertServiceImpl implements AlertService {

	private static final Logger log = LoggerFactory.getLogger(AlertServiceImpl.class);

	private final ItemAlertStateRepository states;
	private final AlertRuleService rules;
	private final Notifier notifier;

	public AlertServiceImpl(ItemAlertStateRepository states, AlertRuleService rules, Notifier notifier) {
		this.states = states;
		this.rules = rules;
		this.notifier = notifier;
	}

	// Plain listener on purpose: runs in the check's transaction, so the state commits or rolls back with the check.
	@Override
	@EventListener
	public void onItemChecked(ItemCheckedEvent event) {
		// no state row = nothing was ever recorded (only a failed fetch so far): nothing to evaluate
		ItemAlertStateEntity entity = states.findById(event.itemId()).orElse(null);
		if (entity == null) {
			return;
		}
		AlertState before = AlertState.from(entity);
		Evaluation evaluation = AlertEvaluator.evaluate(event.item(), rules.enabledRules(event.itemId()), before,
				event.current(), event.item().silencedAt(Instant.now()));
		evaluation.state().applyTo(entity);
		states.save(entity);
		if (!evaluation.alerts().isEmpty()) {
			String text = AlertMessages.format(event.item(), evaluation.alerts(), before.lastObservedPrice(),
					event.current() == null ? null : event.current().price());
			sendAfterCommit(text);
		}
	}

	/** Sends once the check has committed (a rolled-back check never notifies); a failed send never fails the check. */
	private void sendAfterCommit(String text) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			send(text);
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				send(text);
			}
		});
	}

	private void send(String text) {
		try {
			notifier.send(text);
		} catch (RuntimeException e) {
			log.error("Could not send alert:\n{}", text, e);
		}
	}
}
