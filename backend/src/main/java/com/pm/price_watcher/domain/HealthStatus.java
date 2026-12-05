package com.pm.price_watcher.domain;

/** Computed health of a watched item; worst first: DEAD_LISTING > PARSER_BROKEN > STALE > OK. */
public enum HealthStatus {
	OK, STALE, PARSER_BROKEN, DEAD_LISTING
}
