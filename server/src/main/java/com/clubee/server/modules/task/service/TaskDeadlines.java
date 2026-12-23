package com.clubee.server.modules.task.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.common.time.DayRange;
import java.time.Instant;
import java.time.LocalDate;

final class TaskDeadlines {

	static final int REMINDER_DAYS_MAX = 14;

	private TaskDeadlines() {
	}

	static boolean isDueSoon(Instant dueAt, int reminderDays, Instant now) {
		return reminderDays > 0 && !dueAt.isBefore(now) && dueAt.isBefore(windowEnd(reminderDays, now));
	}

	static Instant windowEnd(int reminderDays, Instant now) {
		LocalDate lastDay = DateText.dayOf(now).plusDays(reminderDays);
		return DayRange.of(lastDay, lastDay).end();
	}

}
