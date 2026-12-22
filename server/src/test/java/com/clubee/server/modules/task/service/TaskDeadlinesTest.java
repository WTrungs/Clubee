package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TaskDeadlinesTest {

	private static final Instant NOW = Instant.parse("2026-11-10T16:30:00Z");

	@ParameterizedTest
	@CsvSource({
		"2026-11-10T16:29:59Z, 2, false",
		"2026-11-10T16:30:00Z, 2, true",
		"2026-11-12T16:59:59Z, 2, true",
		"2026-11-12T17:00:00Z, 2, false",
		"2026-11-11T16:59:59Z, 1, true",
		"2026-11-11T17:00:00Z, 1, false",
		"2026-11-10T16:45:00Z, 0, false"
	})
	void reminderWindowRunsToTheEndOfTheLastCalendarDay(Instant dueAt, int reminderDays, boolean dueSoon) {
		assertThat(TaskDeadlines.isDueSoon(dueAt, reminderDays, NOW)).isEqualTo(dueSoon);
	}

	@Test
	void windowEndFollowsVietnamCalendarDays() {
		assertThat(TaskDeadlines.windowEnd(2, NOW)).isEqualTo(Instant.parse("2026-11-12T17:00:00Z"));
		assertThat(TaskDeadlines.windowEnd(2, Instant.parse("2026-11-10T17:00:00Z")))
			.isEqualTo(Instant.parse("2026-11-13T17:00:00Z"));
	}

}
