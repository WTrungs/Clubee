package com.clubee.server.modules.statistics.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.api.AttendanceStatistics;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.statistics.dto.DepartmentReportResponse;
import com.clubee.server.modules.statistics.dto.ReportDepartmentResponse;
import com.clubee.server.modules.task.api.TaskStatistics;
import com.clubee.server.modules.task.api.TaskTally;
import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DepartmentReportService {

	private final StatisticsGate gate;

	private final ClubAccess clubAccess;

	private final DepartmentQuery departmentQuery;

	private final ReportPeriodApi periodApi;

	private final MembershipQuery membershipQuery;

	private final AccountDirectory accountDirectory;

	private final TaskStatistics taskStatistics;

	private final AttendanceStatistics attendanceStatistics;

	private final ReportExporter exporter;

	private final AuditTrail auditTrail;

	private final Clock clock;

	@Transactional(readOnly = true)
	public List<ReportDepartmentResponse> departments(UUID clubId, UUID accountId) {
		gate.requireMember(clubId, accountId);
		return departmentQuery.findActive(clubId).stream()
			.filter(department -> canView(clubId, accountId, department))
			.map(DepartmentReportService::refOf)
			.toList();
	}

	@Transactional(readOnly = true)
	public DepartmentReportResponse report(UUID clubId, UUID departmentId, UUID accountId, ReportPeriodQuery query) {
		gate.requireMember(clubId, accountId);
		return build(clubId, requireDepartment(clubId, departmentId, accountId), query);
	}

	@Transactional
	public ExportedFile export(UUID clubId, UUID departmentId, UUID accountId, String format,
		ReportPeriodQuery query) {
		ClubSnapshot club = gate.requireMember(clubId, accountId);
		DepartmentView department = requireDepartment(clubId, departmentId, accountId);
		ExportFormat exportFormat = StatisticsGate.requireFormat(format);
		DepartmentReportResponse report = build(clubId, department, query);
		String title = "Báo cáo Ban " + department.name();
		ExportedFile file = exporter.export(DepartmentReportDocument.of(report, title, club.name()), exportFormat,
			LocalDate.now(clock));
		auditTrail.recordExport(accountId, clubId, title, exportFormat, report.rows().size());
		return file;
	}

	private DepartmentView requireDepartment(UUID clubId, UUID departmentId, UUID accountId) {
		DepartmentView department = departmentQuery.find(clubId, departmentId)
			.orElseThrow(() -> new BusinessException(ErrorCode.DEPARTMENT_NOT_FOUND));
		if (!canView(clubId, accountId, department)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.report.forbidden.department");
		}
		return department;
	}

	private boolean canView(UUID clubId, UUID accountId, DepartmentView department) {
		return clubAccess.can(clubId, accountId, Permission.RPT_02, AccessScope.department(department.id()));
	}

	private DepartmentReportResponse build(UUID clubId, DepartmentView department, ReportPeriodQuery query) {
		ReportRange range = periodApi.resolve(clubId, query);
		List<MembershipView> members = membershipQuery.findRosterByClub(clubId).stream()
			.filter(member -> department.id().equals(member.mainDepartmentId()))
			.toList();
		return new DepartmentReportResponse(refOf(department), range,
			rowsOf(clubId, members, departmentQuery.leadsOf(clubId, department.id()), range));
	}

	private List<DepartmentReportResponse.Row> rowsOf(UUID clubId, List<MembershipView> members,
		Map<UUID, PositionRole> leads, ReportRange range) {
		List<UUID> accountIds = members.stream().map(MembershipView::accountId).toList();
		Map<UUID, PersonName> names = accountDirectory.namesOf(accountIds);
		Map<UUID, TaskTally> tasks = taskStatistics.talliesOf(clubId, accountIds, range.from(), range.to());
		Map<UUID, AttendanceTally> attendance = attendanceStatistics.talliesOf(clubId, accountIds, range.from(),
			range.to());
		Comparator<MembershipView> leadsFirst = Comparator.comparing(member -> leads.get(member.accountId()),
			Comparator.nullsLast(Comparator.naturalOrder()));
		return members.stream()
			.sorted(leadsFirst
				.thenComparing(member -> names.get(member.accountId()).fullName(),
					Collator.getInstance(Locale.of("vi")))
				.thenComparing(MembershipView::accountId))
			.map(member -> new DepartmentReportResponse.Row(names.get(member.accountId()), member.status(),
				titleOf(leads.get(member.accountId())), tasks.get(member.accountId()),
				attendance.get(member.accountId())))
			.toList();
	}

	private static String titleOf(PositionRole lead) {
		return lead == null ? null : lead.title();
	}

	private static ReportDepartmentResponse refOf(DepartmentView department) {
		return new ReportDepartmentResponse(department.id(), department.name());
	}

}
