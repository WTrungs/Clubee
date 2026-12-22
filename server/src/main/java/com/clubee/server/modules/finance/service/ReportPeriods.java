package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.finance.dto.ReportPeriodOptionResponse;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

final class ReportPeriods {

	static final String MONTH = "MONTH";

	static final String SEMESTER = "SEMESTER";

	static final String TERM = "TERM";

	private static final int MONTH_COUNT = 12;

	private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MM/yyyy");

	private static final Map<String, String> SEMESTER_NAMES = Map.of("S1", "Học kỳ 1", "S2", "Học kỳ 2", "SUMMER",
		"Học kỳ hè");

	private ReportPeriods() {
	}

	static List<ReportPeriodOptionResponse> months(LocalDate today) {
		YearMonth current = YearMonth.from(today);
		return IntStream.range(0, MONTH_COUNT)
			.mapToObj(current::minusMonths)
			.map(month -> new ReportPeriodOptionResponse(MONTH, month.toString(), "Tháng " + month.format(MONTH_LABEL),
				month.atDay(1), month.atEndOfMonth()))
			.toList();
	}

	static List<ReportPeriodOptionResponse> semesters(ClubFinanceSettings settings, LocalDate foundedOn,
		LocalDate today) {
		MonthDay firstSemester = monthDay(settings.semester1Start());
		List<Mark> marks = new ArrayList<>();
		marks.add(new Mark("S1", firstSemester));
		marks.add(new Mark("S2", monthDay(settings.semester2Start())));
		if (settings.summerStart() != null && !settings.summerStart().isBlank()) {
			marks.add(new Mark("SUMMER", monthDay(settings.summerStart())));
		}
		List<Start> starts = new ArrayList<>();
		for (int year = foundedOn.getYear() - 1; year <= today.getYear() + 1; year++) {
			for (Mark mark : marks) {
				boolean sameSchoolYear = "S1".equals(mark.code()) || mark.day().compareTo(firstSemester) >= 0;
				starts.add(new Start(mark.code(), mark.day().atYear(year), sameSchoolYear ? year : year - 1));
			}
		}
		starts.sort(Comparator.comparing(Start::from));
		List<ReportPeriodOptionResponse> periods = new ArrayList<>();
		for (int index = 0; index < starts.size() - 1; index++) {
			Start start = starts.get(index);
			LocalDate to = starts.get(index + 1).from().minusDays(1);
			if (start.from().isAfter(today) || to.isBefore(foundedOn)) {
				continue;
			}
			periods.add(new ReportPeriodOptionResponse(SEMESTER, start.schoolYear() + "-" + start.code(),
				SEMESTER_NAMES.get(start.code()) + " " + start.schoolYear() + "–" + (start.schoolYear() + 1),
				start.from(), to));
		}
		Collections.reverse(periods);
		return periods;
	}

	static List<ReportPeriodOptionResponse> terms(List<TermView> terms, LocalDate today) {
		return terms.stream()
			.sorted(Comparator.comparing(TermView::startOn).reversed())
			.map(term -> new ReportPeriodOptionResponse(TERM, term.id().toString(), term.name(),
				term.startOn(), term.endOn() == null ? today : term.endOn()))
			.toList();
	}

	private static MonthDay monthDay(String value) {
		return MonthDay.parse("--" + value.strip());
	}

	private record Mark(String code, MonthDay day) {
	}

	private record Start(String code, LocalDate from, int schoolYear) {
	}

}
