package com.clubee.server.common.text;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public final class DateText {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private DateText() {
	}

	public static String date(LocalDate day) {
		return DATE.format(day);
	}

}
