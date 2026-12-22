package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.finance.dto.ReportPeriodOptionResponse;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReportPeriodsTest {

	@Test
	void twelveMonthsNewestFirst() {
		List<ReportPeriodOptionResponse> months = ReportPeriods.months(TODAY);

		assertThat(months).hasSize(12);
		assertThat(months.getFirst()).isEqualTo(new ReportPeriodOptionResponse("MONTH", "2026-12", "Tháng 12/2026",
			LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
		assertThat(months.getLast().key()).isEqualTo("2026-01");
		assertThat(ReportPeriods.months(LocalDate.of(2028, 3, 5)).get(1).to()).isEqualTo(LocalDate.of(2028, 2, 29));
	}

	@Test
	void semestersRunUntilNextMarkAndStopAtFounding() {
		List<ReportPeriodOptionResponse> semesters = ReportPeriods.semesters(
			new ClubFinanceSettings(200_000, 14, "09-01", "02-01", null), LocalDate.of(2025, 10, 15), TODAY);

		assertThat(semesters).extracting(ReportPeriodOptionResponse::key)
			.containsExactly("2026-S1", "2025-S2", "2025-S1");
		assertThat(semesters.getFirst()).isEqualTo(new ReportPeriodOptionResponse("SEMESTER", "2026-S1",
			"Học kỳ 1 2026–2027", LocalDate.of(2026, 9, 1), LocalDate.of(2027, 1, 31)));
		assertThat(semesters.get(1).to()).isEqualTo(LocalDate.of(2026, 8, 31));
	}

	@Test
	void summerBelongsToPreviousSchoolYear() {
		List<ReportPeriodOptionResponse> semesters = ReportPeriods.semesters(
			new ClubFinanceSettings(200_000, 14, "09-01", "02-01", "06-15"), LocalDate.of(2026, 3, 1), TODAY);

		assertThat(semesters).extracting(ReportPeriodOptionResponse::key)
			.containsExactly("2026-S1", "2025-SUMMER", "2025-S2");
		assertThat(semesters.get(1).label()).isEqualTo("Học kỳ hè 2025–2026");
		assertThat(semesters.get(1).from()).isEqualTo(LocalDate.of(2026, 6, 15));
		assertThat(semesters.get(2).to()).isEqualTo(LocalDate.of(2026, 6, 14));
	}

	@Test
	void termsNewestFirst() {
		UUID clubId = UUID.randomUUID();
		TermView first = new TermView(UUID.randomUUID(), clubId, "Nhiệm kỳ đầu tiên", LocalDate.of(2025, 9, 1),
			LocalDate.of(2026, 8, 31), TermStatus.CLOSED);
		TermView second = new TermView(UUID.randomUUID(), clubId, "Nhiệm kỳ 2026–2027", LocalDate.of(2026, 9, 1),
			LocalDate.of(2027, 8, 31), TermStatus.RUNNING);

		assertThat(ReportPeriods.terms(List.of(first, second), TODAY))
			.extracting(ReportPeriodOptionResponse::label)
			.containsExactly("Nhiệm kỳ 2026–2027", "Nhiệm kỳ đầu tiên");
	}

}
