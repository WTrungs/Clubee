package com.clubee.server.modules.attendance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

class AttendanceTallyTest {

	@Test
	void rateLeavesExcusedOutOfTheDenominator() {
		AttendanceTally tally = AttendanceTally.of(5, 1, 2, 3);

		assertThat(tally.total()).isEqualTo(11);
		assertThat(tally.rate()).isCloseTo(6.0 / 9, within(1e-9));
	}

	@Test
	void rateIsNullWhenNobodyCounts() {
		assertThat(AttendanceTally.EMPTY.rate()).isNull();
		assertThat(AttendanceTally.of(0, 0, 4, 0).rate()).isNull();
		assertThat(AttendanceTally.of(0, 0, 0, 2).rate()).isZero();
	}

	@Test
	void sumAddsCountsInsteadOfAveragingRates() {
		AttendanceTally sum = AttendanceTally.sum(List.of(AttendanceTally.of(1, 0, 0, 0),
			AttendanceTally.of(0, 0, 1, 3)));

		assertThat(sum).isEqualTo(AttendanceTally.of(1, 0, 1, 3));
		assertThat(sum.rate()).isEqualTo(0.25);
		assertThat(AttendanceTally.sum(List.of())).isEqualTo(AttendanceTally.EMPTY);
	}

}
