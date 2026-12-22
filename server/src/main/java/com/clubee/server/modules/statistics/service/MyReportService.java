package com.clubee.server.modules.statistics.service;

import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.attendance.api.AttendanceEntry;
import com.clubee.server.modules.attendance.api.AttendanceHistory;
import com.clubee.server.modules.attendance.api.AttendanceStatistics;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.contribution.api.ContributionStatistics;
import com.clubee.server.modules.finance.api.FinanceStatistics;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.statistics.dto.MyAttendancePageResponse;
import com.clubee.server.modules.statistics.dto.MyReportResponse;
import com.clubee.server.modules.task.api.TaskStatistics;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MyReportService {

	static final int PAGE_SIZE = 20;

	private final StatisticsGate gate;

	private final ReportPeriodApi periodApi;

	private final AttendanceStatistics attendanceStatistics;

	private final TaskStatistics taskStatistics;

	private final FinanceStatistics financeStatistics;

	private final ContributionStatistics contributionStatistics;

	private final AccountDirectory accountDirectory;

	private final ReportExporter exporter;

	private final Clock clock;

	@Transactional(readOnly = true)
	public MyAttendancePageResponse attendance(UUID accountId, String clubId, ReportPeriodQuery query, int page,
		int size) {
		ClubSnapshot club = gate.requireEverJoined(clubId, accountId);
		ReportRange range = periodApi.resolve(club.id(), query);
		AttendanceHistory history = attendanceStatistics.historyOf(club.id(), accountId, range.from(), range.to());
		PageResponse<MyAttendancePageResponse.Row> slice = Pages.slice(history.entries(), page, size, PAGE_SIZE,
			MyReportService::toRow);
		return new MyAttendancePageResponse(slice.content(), slice.page(), slice.size(), slice.totalElements(),
			slice.totalPages(), range, history.tally());
	}

	@Transactional(readOnly = true)
	public MyReportResponse report(UUID accountId, String clubId, ReportPeriodQuery query) {
		return build(gate.requireEverJoined(clubId, accountId), accountId, query).toResponse();
	}

	@Transactional(readOnly = true)
	public ExportedFile export(UUID accountId, String clubId, String format, ReportPeriodQuery query) {
		ClubSnapshot club = gate.requireEverJoined(clubId, accountId);
		ExportFormat exportFormat = StatisticsGate.requireFormat(format);
		MyReport report = build(club, accountId, query);
		String fullName = accountDirectory.namesOf(List.of(accountId)).get(accountId).fullName();
		return exporter.export(MyReportDocument.of(report, fullName), exportFormat, LocalDate.now(clock));
	}

	private MyReport build(ClubSnapshot club, UUID accountId, ReportPeriodQuery query) {
		ReportRange range = periodApi.resolve(club.id(), query);
		return new MyReport(club, range,
			attendanceStatistics.historyOf(club.id(), accountId, range.from(), range.to()).tally(),
			taskStatistics.tallyOf(club.id(), accountId, range.from(), range.to()),
			financeStatistics.duesOf(club.id(), accountId, range.from(), range.to()),
			contributionStatistics.totalsOf(club.id(), accountId, range.from(), range.to()));
	}

	private static MyAttendancePageResponse.Row toRow(AttendanceEntry entry) {
		return new MyAttendancePageResponse.Row(entry.id(),
			new MyAttendancePageResponse.Activity(entry.activityType(), entry.activityId(), entry.title()),
			entry.date(), entry.status(), entry.method(), entry.edited());
	}

}
