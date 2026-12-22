package com.clubee.server.modules.statistics.service;

import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.api.EventAttendanceStatistics;
import com.clubee.server.modules.attendance.api.EventAttendanceSummary;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.event.api.EventReportAccess;
import com.clubee.server.modules.event.api.EventReportQuery;
import com.clubee.server.modules.event.api.EventReportSource;
import com.clubee.server.modules.finance.api.FinanceStatistics;
import com.clubee.server.modules.statistics.dto.EventReportResponse;
import com.clubee.server.modules.task.api.SubcommitteeTasks;
import com.clubee.server.modules.task.api.TaskProgress;
import com.clubee.server.modules.task.api.TaskStatistics;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventReportService {

	private final EventReportQuery eventQuery;

	private final EventAttendanceStatistics attendanceStatistics;

	private final TaskStatistics taskStatistics;

	private final FinanceStatistics financeStatistics;

	private final AccountDirectory accountDirectory;

	private final ReportExporter exporter;

	private final AuditTrail auditTrail;

	private final Clock clock;

	@Transactional(readOnly = true)
	public EventReportResponse report(UUID clubId, UUID eventId, UUID accountId) {
		return build(eventQuery.requireAccess(clubId, eventId, accountId));
	}

	@Transactional
	public ExportedFile export(UUID clubId, UUID eventId, UUID accountId, String format) {
		EventReportAccess access = eventQuery.requireAccess(clubId, eventId, accountId);
		ExportFormat exportFormat = StatisticsGate.requireFormat(format);
		EventReportResponse report = build(access);
		String title = "Báo cáo sự kiện " + access.eventName();
		ExportedFile file = exporter.export(
			EventReportDocument.of(report, title, access.eventName(), Instant.now(clock)), exportFormat,
			LocalDate.now(clock));
		if (report.staff() != null) {
			auditTrail.recordExport(accountId, clubId, title, exportFormat, report.staff().size());
		}
		return file;
	}

	private EventReportResponse build(EventReportAccess access) {
		EventReportSource source = eventQuery.sourceOf(access);
		EventAttendanceSummary attendance = attendanceStatistics.summaryOf(access.clubId(), access.eventId());
		SubcommitteeTasks tasks = taskStatistics.subcommitteeTasks(access.clubId(),
			source.subcommittees().stream().map(EventReportSource.Subcommittee::id).toList());
		return new EventReportResponse(registrationsOf(source.registrations(), attendance.guestsCheckedIn()),
			attendance.days(), tasksOf(source.subcommittees(), tasks),
			access.leadOrBoard() ? staffOf(source.crew(), tasks, attendance) : null, fundOf(access));
	}

	private static EventReportResponse.Registrations registrationsOf(EventReportSource.Registrations source,
		long guestsCheckedIn) {
		return new EventReportResponse.Registrations(source.capacity(), source.confirmed(), source.waitlisted(),
			source.reconfirmPending(), source.cancelled(), source.guests(), guestsCheckedIn);
	}

	private static EventReportResponse.Tasks tasksOf(List<EventReportSource.Subcommittee> subcommittees,
		SubcommitteeTasks tasks) {
		return new EventReportResponse.Tasks(
			EventReportResponse.TaskCounts.of(TaskProgress.sum(tasks.bySubcommittee().values())),
			subcommittees.stream()
				.map(item -> new EventReportResponse.SubcommitteeRow(item.id(), item.name(),
					EventReportResponse.TaskCounts.of(
						tasks.bySubcommittee().getOrDefault(item.id(), TaskProgress.EMPTY))))
				.toList());
	}

	private List<EventReportResponse.StaffRow> staffOf(List<EventReportSource.CrewMember> crew,
		SubcommitteeTasks tasks, EventAttendanceSummary attendance) {
		Map<UUID, PersonName> names = accountDirectory
			.namesOf(crew.stream().map(EventReportSource.CrewMember::accountId).toList());
		return crew.stream()
			.map(member -> {
				TaskProgress owned = tasks.byOwner().getOrDefault(member.accountId(), TaskProgress.EMPTY);
				return new EventReportResponse.StaffRow(
					new EventReportResponse.Person(member.accountId(), names.get(member.accountId()).fullName()),
					member.subcommitteeName(), member.role(), owned.open(), owned.done(), owned.overdue(),
					attendance.presentDays().getOrDefault(member.accountId(), 0L), attendance.startedDays());
			})
			.toList();
	}

	private EventReportResponse.Fund fundOf(EventReportAccess access) {
		return financeStatistics.eventFund(access.eventId())
			.map(fund -> new EventReportResponse.Fund(fund.balance(), fund.income(), fund.expense(),
				access.leadOrBoard() ? fund.pendingCount() : null, access.leadOrBoard() ? fund.pendingAmount() : null,
				fund.openAdvanceCount()))
			.orElse(null);
	}

}
