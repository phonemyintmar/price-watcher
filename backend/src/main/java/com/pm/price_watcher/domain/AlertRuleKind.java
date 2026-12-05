package com.pm.price_watcher.domain;

/** Alert rule discriminator (`kind` on the wire). Only PERCENT_DROP carries a percent. */
public enum AlertRuleKind {
	AT_OR_BELOW_TARGET, PERCENT_DROP, ALL_TIME_LOW, BACK_IN_STOCK, PRICE_INCREASE
}
