package com.clubee.server.modules.statistics.service;

import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.modules.asset.api.AssetStatistics;
import com.clubee.server.modules.attendance.api.AttendanceStatistics;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.event.api.EventStatistics;
import com.clubee.server.modules.finance.api.FinanceStatistics;
import com.clubee.server.modules.member.api.MembershipStatistics;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.statistics.dto.ClubReportResponse;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClubReportService {

	private final StatisticsGate gate;

	private final ReportPeriodApi periodApi;

	private final MembershipStatistics membershipStatistics;

	private final AttendanceStatistics attendanceStatistics;

	private final EventStatistics eventStatistics;

	private final FinanceStatistics financeStatistics;

	private final AssetStatistics assetStatistics;

	private final DepartmentQuery departments;

	private final ReportExporter exporter;

	private final Clock clock;

	@Transactional(readOnly = true)
	public ClubReportResponse report(UUID clubId, UUID accountId, ReportPeriodQuery query) {
		return build(gate.requireClubReport(clubId, accountId), query).toResponse();
	}

	@Transactional(readOnly = true)
	public ExportedFile export(UUID clubId, UUID accountId, String format, ReportPeriodQuery query) {
		ClubSnapshot club = gate.requireClubReport(clubId, accountId);
		ExportFormat exportFormat = StatisticsGate.requireFormat(format);
		return exporter.export(ClubReportDocument.of(build(club, query)), exportFormat, LocalDate.now(clock));
	}

	private ClubReport build(ClubSnapshot club, ReportPeriodQuery query) {
		ReportRange range = periodApi.resolve(club.id(), query);
		return new ClubReport(club, range, membershipStatistics.countsOf(club.id(), range.from(), range.to()),
			attendanceStatistics.startedSessions(club.id(), range.from(), range.to()),
			departments.findAll(club.id()).stream()
				.collect(Collectors.toMap(ClubDepartment::id, ClubDepartment::name)),
			eventStatistics.statusCounts(club.id(), range.from(), range.to()),
			financeStatistics.clubTotals(club.id(), range.from(), range.to()),
			assetStatistics.totalsOf(club.id(), range.from(), range.to()));
	}

}
