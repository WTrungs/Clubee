package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class JoinedOnRuleTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

	private static final LocalDate FOUNDED_ON = LocalDate.of(2020, 9, 1);

	private static final JoinedOnRule RULE = new JoinedOnRule(TODAY, FOUNDED_ON, LocalDate.of(2025, 6, 30),
		LocalDate.of(2026, 3, 1));

	@ParameterizedTest
	@CsvSource(nullValues = "-", value = {
		"2026-02-30, Ngày gia nhập không hợp lệ.",
		"'', Ngày gia nhập không hợp lệ.",
		"2026-12-29, Ngày gia nhập không được sau hôm nay.",
		"2020-08-31, Ngày gia nhập không được trước ngày thành lập CLB (01/09/2020).",
		"2025-06-29, Ngày gia nhập phải từ ngày rời CLB lần trước (30/06/2025).",
		"2025-06-30, -",
		"2026-03-01, -",
		"2026-03-02, Ngày gia nhập không được sau ngày bắt đầu chức vụ đầu tiên (01/03/2026)."
	})
	void boundsAreInclusive(String joinedOn, String message) {
		assertThat(RULE.violation(joinedOn).orElse(null)).isEqualTo(message);
	}

	@Test
	void missingBoundsAreIgnored() {
		JoinedOnRule rule = new JoinedOnRule(TODAY, FOUNDED_ON, null, null);

		assertThat(rule.violation("2020-09-01")).isEmpty();
		assertThat(rule.violation("2026-12-28")).isEmpty();
	}

}
