package com.clubee.server.common.text;

import com.clubee.server.common.config.ClockConfig;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public final class DateText {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ClockConfig.ZONE);

	private DateText() {
	}

	public static LocalDate dayOf(Instant moment) {
		return LocalDate.ofInstant(moment, ClockConfig.ZONE);
	}

	public static String date(LocalDate day) {
		return DATE.format(day);
	}

	public static String date(Instant moment) {
		return date(dayOf(moment));
	}

	public static String time(Instant moment) {
		return TIME.format(moment);
	}

	public static String dateTime(Instant moment) {
		return time(moment) + " " + date(moment);
	}

	public static String range(Instant startAt, Instant endAt) {
		return dayOf(startAt).equals(dayOf(endAt))
			? time(startAt) + " – " + time(endAt) + ", " + date(startAt)
			: dateTime(startAt) + " – " + dateTime(endAt);
	}

}
