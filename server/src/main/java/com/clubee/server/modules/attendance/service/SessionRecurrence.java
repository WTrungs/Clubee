package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.entity.RecurrenceFrequency;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

final class SessionRecurrence {

	static final int MAX_SESSIONS = 52;

	static final int MAX_DAYS = 366;

	private SessionRecurrence() {
	}

	static List<LocalDate> generateDays(LocalDate firstDay, RecurrenceFrequency frequency, LocalDate until) {
		if (firstDay == null || frequency == null || until == null || until.isBefore(firstDay)) {
			return List.of();
		}
		List<LocalDate> days = new ArrayList<>();
		if (frequency == RecurrenceFrequency.WEEKLY) {
			for (LocalDate day = firstDay; !day.isAfter(until) && days.size() <= MAX_SESSIONS; day = day.plusWeeks(1)) {
				days.add(day);
			}
			return days;
		}
		int dayOfMonth = firstDay.getDayOfMonth();
		YearMonth startMonth = YearMonth.from(firstDay);
		for (int offset = 0; days.size() <= MAX_SESSIONS; offset++) {
			YearMonth ym = startMonth.plusMonths(offset);
			if (dayOfMonth > ym.lengthOfMonth()) {
				continue;
			}
			LocalDate candidate = ym.atDay(dayOfMonth);
			if (candidate.isAfter(until)) {
				break;
			}
			days.add(candidate);
		}
		return days;
	}

	static String validate(LocalDate firstDay, RecurrenceFrequency frequency, LocalDate until) {
		if (until == null) {
			return "validation.session.recurrence.until";
		}
		if (!until.isAfter(firstDay)) {
			return "validation.session.recurrence.afterFirst";
		}
		if (ChronoUnit.DAYS.between(firstDay, until) > MAX_DAYS) {
			return "validation.session.recurrence.maxDays";
		}
		int count = generateDays(firstDay, frequency, until).size();
		if (count < 2) {
			return "validation.session.recurrence.minCount";
		}
		if (count > MAX_SESSIONS) {
			return "validation.session.recurrence.maxCount";
		}
		return null;
	}

}
