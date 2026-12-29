package io.github.csdave420.fluidemc.client;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;

final class EmcFormat {

	private static final BigInteger SHORTEN_FROM = BigInteger.TEN.pow(15);
	private static final String[] NAMES = {"Quadrillion", "Quintillion", "Sextillion", "Septillion", "Octillion", "Nonillion", "Decillion", "Undecillion",
										   "Duodecillion", "Tredecillion", "Quattuordecillion", "Quindecillion", "Sexdecillion", "Septendecillion",
										   "Octodecillion", "Novemdecillion", "Vigintillion"};

	private EmcFormat() {
	}

	static String full(BigInteger emc) {
		return String.format("%,d", emc);
	}

	static String full(long emc) {
		return String.format("%,d", emc);
	}

	/**
	 * Writes out everything below a quadrillion, and names what is above
	 */
	static String shorten(BigInteger emc) {
		if (emc.compareTo(SHORTEN_FROM) < 0) {
			return full(emc);
		}
		int group = (emc.toString().length() - 1) / 3;
		if (group - 5 >= NAMES.length) {
			return new BigDecimal(emc).round(new MathContext(4, RoundingMode.DOWN)).toString();
		}
		//Round down, so it never looks like there is more than there is
		return new BigDecimal(emc).movePointLeft(group * 3).setScale(2, RoundingMode.DOWN).toPlainString() + " " + NAMES[group - 5];
	}
}
