package com.pm.price_watcher.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Baht formatting shared by user-facing texts (health reasons, deal explanations, Telegram). */
public final class Money {

	private Money() {
	}

	/** "฿1,290" / "฿89.5": en-US grouping, at most 2 fraction digits (same as the frontend's formatThb). */
	public static String formatThb(BigDecimal price) {
		DecimalFormat format = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));
		format.setRoundingMode(RoundingMode.HALF_UP);
		return "฿" + format.format(price);
	}
}
