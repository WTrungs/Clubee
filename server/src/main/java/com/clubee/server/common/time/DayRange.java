package com.clubee.server.common.time;

import com.clubee.server.common.config.ClockConfig;
import java.time.Instant;
import java.time.LocalDate;

public record DayRange(Instant start, Instant end) {

	public static DayRange of(LocalDate from, LocalDate to) {
		return new DayRange(startOf(from), startOf(to.plusDays(1)));
	}

	private static Instant startOf(LocalDate day) {
		return day.atStartOfDay(ClockConfig.ZONE).toInstant();
	}

}
