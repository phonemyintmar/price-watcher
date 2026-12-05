package com.pm.price_watcher.domain;

/** "Is this a real deal?" verdict of a deal assessment. */
public enum DealVerdict {
	REAL_DEAL, NORMAL, PRICIER_THAN_USUAL, FAKE_DISCOUNT, INSUFFICIENT_DATA
}
