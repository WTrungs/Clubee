package com.clubee.server.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DateTextTest {

	private static final Instant EVENING = Instant.parse("2026-12-22T16:30:00Z");

	private static final Instant AFTER_MIDNIGHT = Instant.parse("2026-12-22T17:05:00Z");

	@Test
	void momentsAreWrittenInVietnamTime() {
		assertThat(DateText.dayOf(EVENING)).isEqualTo(LocalDate.of(2026, 12, 22));
		assertThat(DateText.dayOf(AFTER_MIDNIGHT)).isEqualTo(LocalDate.of(2026, 12, 23));
		assertThat(DateText.date(AFTER_MIDNIGHT)).isEqualTo("23/12/2026");
		assertThat(DateText.date(LocalDate.of(2026, 1, 5))).isEqualTo("05/01/2026");
		assertThat(DateText.time(AFTER_MIDNIGHT)).isEqualTo("00:05");
		assertThat(DateText.dateTime(EVENING)).isEqualTo("23:30 22/12/2026");
	}

	@Test
	void rangeRepeatsTheDayOnlyWhenItChanges() {
		assertThat(DateText.range(EVENING.minusSeconds(5400), EVENING)).isEqualTo("22:00 – 23:30, 22/12/2026");
		assertThat(DateText.range(EVENING, AFTER_MIDNIGHT)).isEqualTo("23:30 22/12/2026 – 00:05 23/12/2026");
	}

}
