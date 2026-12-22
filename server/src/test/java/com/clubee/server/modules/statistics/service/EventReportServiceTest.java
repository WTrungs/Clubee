package com.clubee.server.modules.statistics.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.attendance.api.EventAttendanceStatistics;
import com.clubee.server.modules.attendance.api.EventAttendanceSummary;
import com.clubee.server.modules.attendance.api.EventDayTally;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.event.api.EventReportAccess;
import com.clubee.server.modules.event.api.EventReportQuery;
import com.clubee.server.modules.event.api.EventReportSource;
import com.clubee.server.modules.finance.api.EventFundTotals;
import com.clubee.server.modules.finance.api.FinanceStatistics;
import com.clubee.server.modules.statistics.ExportReader;
import com.clubee.server.modules.statistics.dto.EventReportResponse;
import com.clubee.server.modules.task.api.SubcommitteeTasks;
import com.clubee.server.modules.task.api.TaskProgress;
import com.clubee.server.modules.task.api.TaskStatistics;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EventReportServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID EVENT_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	private static final LocalDate DAY = LocalDate.of(2026, 12, 17);

	private final UUID leadId = UUID.randomUUID();

	private final UUID staffId = UUID.randomUUID();

	private final UUID outsiderId = UUID.randomUUID();

	private final UUID logisticsId = UUID.randomUUID();

	private final UUID mediaId = UUID.randomUUID();

	@Mock
	private EventReportQuery eventQuery;

	@Mock
	private EventAttendanceStatistics attendanceStatistics;

	@Mock
	private TaskStatistics taskStatistics;

	@Mock
	private FinanceStatistics financeStatistics;

	@Mock
	private AccountDirectory accountDirectory;

	private final AuditTrail auditTrail = Mockito.mock(AuditTrail.class, Mockito.CALLS_REAL_METHODS);

	private EventReportService service;

	@BeforeEach
	void setUp() {
		service = new EventReportService(eventQuery, attendanceStatistics, taskStatistics, financeStatistics,
			accountDirectory, new ReportExporter(), auditTrail, Clock.fixed(NOW, ClockConfig.ZONE));
		EventReportAccess lead = new EventReportAccess(EVENT_ID, CLUB_ID, "Hội trại", true);
		EventReportAccess staff = new EventReportAccess(EVENT_ID, CLUB_ID, "Hội trại", false);
		when(eventQuery.requireAccess(CLUB_ID, EVENT_ID, leadId)).thenReturn(lead);
		when(eventQuery.requireAccess(CLUB_ID, EVENT_ID, staffId)).thenReturn(staff);
		when(eventQuery.requireAccess(CLUB_ID, EVENT_ID, outsiderId))
			.thenThrow(new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		givenSource(50);
		when(attendanceStatistics.summaryOf(CLUB_ID, EVENT_ID)).thenReturn(new EventAttendanceSummary(
			List.of(new EventDayTally(DAY, true, 3, AttendanceTally.of(1, 1, 0, 1)),
				new EventDayTally(DAY.plusDays(1), false, 3, AttendanceTally.EMPTY)),
			1, Map.of(staffId, 1L), 2));
		when(taskStatistics.subcommitteeTasks(CLUB_ID, List.of(logisticsId, mediaId))).thenReturn(new SubcommitteeTasks(
			Map.of(logisticsId, new TaskProgress(4, 1, 1, 0, 2, 1)),
			Map.of(staffId, new TaskProgress(4, 1, 1, 0, 2, 1))));
		when(financeStatistics.eventFund(EVENT_ID))
			.thenReturn(Optional.of(new EventFundTotals(200_000, 300_000, 100_000, 2, 50_000, 1)));
		when(accountDirectory.namesOf(List.of(leadId, staffId))).thenReturn(Map.of(leadId,
			new PersonName(leadId, "Trần Trưởng Ban"), staffId, new PersonName(staffId, "Nguyễn Văn An")));
	}

	@Test
	void leadSeesEveryPart() {
		EventReportResponse report = service.report(CLUB_ID, EVENT_ID, leadId);

		assertThat(report.registrations()).isEqualTo(new EventReportResponse.Registrations(50, 3, 1, 0, 2, 3, 2));
		assertThat(report.attendance()).extracting(EventDayTally::day).containsExactly(DAY, DAY.plusDays(1));
		EventReportResponse.TaskCounts logistics = new EventReportResponse.TaskCounts(4, 1, 1, 0, 2, 1);
		assertThat(report.tasks()).isEqualTo(new EventReportResponse.Tasks(logistics, List.of(
			new EventReportResponse.SubcommitteeRow(logisticsId, "Hậu cần", logistics),
			new EventReportResponse.SubcommitteeRow(mediaId, "Truyền thông",
				new EventReportResponse.TaskCounts(0, 0, 0, 0, 0, 0)))));
		assertThat(report.staff()).containsExactly(
			new EventReportResponse.StaffRow(new EventReportResponse.Person(leadId, "Trần Trưởng Ban"), null, "LEAD", 0,
				0, 0, 0, 1),
			new EventReportResponse.StaffRow(new EventReportResponse.Person(staffId, "Nguyễn Văn An"), "Hậu cần",
				"MEMBER", 2, 2, 1, 1, 1));
		assertThat(report.fund())
			.isEqualTo(new EventReportResponse.Fund(200_000, 300_000, 100_000, 2L, 50_000L, 1));
	}

	@Test
	void otherOrganizersGetNoPersonalRowsNorPendingAmounts() {
		EventReportResponse report = service.report(CLUB_ID, EVENT_ID, staffId);

		assertThat(report.staff()).isNull();
		assertThat(report.fund())
			.isEqualTo(new EventReportResponse.Fund(200_000, 300_000, 100_000, null, null, 1));
		assertThat(report.tasks().total().total()).isEqualTo(4);
		verifyNoInteractions(accountDirectory);
	}

	@Test
	void eventWithoutFundReturnsNull() {
		when(financeStatistics.eventFund(EVENT_ID)).thenReturn(Optional.empty());

		assertThat(service.report(CLUB_ID, EVENT_ID, leadId).fund()).isNull();
	}

	@Test
	void accessIsCheckedBeforeFormat() {
		assertError(() -> service.export(CLUB_ID, EVENT_ID, outsiderId, "docx"), ErrorCode.EVENT_NOT_FOUND);
		assertError(() -> service.export(CLUB_ID, EVENT_ID, leadId, "docx"), ErrorCode.VALIDATION);
		assertError(() -> service.export(CLUB_ID, EVENT_ID, leadId, null), ErrorCode.VALIDATION);
		verify(auditTrail, never()).record(any());
	}

	@Test
	void leadExportsPersonalRowsAndLeavesAnAuditTrail() throws Exception {
		ExportedFile file = service.export(CLUB_ID, EVENT_ID, leadId, "xlsx");

		assertThat(file.fileName()).isEqualTo("bao-cao-su-kien-hoi-trai-2026-12-18.xlsx");
		assertThat(ExportReader.sheets(file.content()))
			.containsExactly("Tổng quan", "Điểm danh", "Việc theo tiểu ban", "Nhân sự BTC");
		assertThat(ExportReader.heading(file.content(), "Tổng quan"))
			.containsExactly("Báo cáo sự kiện Hội trại", "Xuất lúc 18/12/2026 10:00");
		assertThat(ExportReader.table(file.content(), "Tổng quan")).containsExactly(List.of("Chỉ số", "Giá trị"),
			List.of("Số chỗ", "50"), List.of("Nhận chỗ", "3"), List.of("Danh sách chờ", "1"),
			List.of("Chờ xác nhận lại", "0"), List.of("Đã hủy", "2"), List.of("Khách mời", "3"),
			List.of("Khách mời đã có mặt", "2"), List.of("Việc của BTC", "4"), List.of("Việc xong", "2"),
			List.of("Việc quá hạn", "1"), List.of("Số dư quỹ", "200000"), List.of("Thu của quỹ", "300000"),
			List.of("Chi của quỹ", "100000"));
		assertThat(ExportReader.table(file.content(), "Điểm danh")).containsExactly(
			List.of("Ngày", "Đã chốt", "Đối tượng", "Có mặt", "Đi muộn", "Có phép", "Vắng", "Tỉ lệ chuyên cần"),
			List.of("17/12/2026", "Có", "3", "1", "1", "0", "1", "67%"),
			List.of("18/12/2026", "Chưa", "3", "0", "0", "0", "0", "—"));
		assertThat(ExportReader.table(file.content(), "Việc theo tiểu ban")).containsExactly(
			List.of("Tiểu ban", "Tổng", "Mới giao", "Đang làm", "Chờ nghiệm thu", "Hoàn thành", "Quá hạn"),
			List.of("Hậu cần", "4", "1", "1", "0", "2", "1"), List.of("Truyền thông", "0", "0", "0", "0", "0", "0"));
		assertThat(ExportReader.table(file.content(), "Nhân sự BTC")).containsExactly(
			List.of("Họ tên", "Tiểu ban", "Đang làm", "Hoàn thành", "Quá hạn", "Ngày có mặt"),
			List.of("Trần Trưởng Ban", "", "0", "0", "0", "0/1"),
			List.of("Nguyễn Văn An", "Hậu cần", "2", "2", "1", "1/1"));
		ArgumentCaptor<AuditRecord> audit = ArgumentCaptor.forClass(AuditRecord.class);
		verify(auditTrail).record(audit.capture());
		assertThat(audit.getValue().clubId()).isEqualTo(CLUB_ID);
		assertThat(audit.getValue().actorId()).isEqualTo(leadId);
		assertThat(audit.getValue().action()).isEqualTo(AuditTrail.EXPORT_REPORT);
		assertThat(audit.getValue().after()).isEqualTo(Map.of("report", "Báo cáo sự kiện Hội trại", "format",
			ExportFormat.XLSX.name(), "rows", 2L));
	}

	@Test
	void exportWithoutPersonalRowsIsNotAudited() throws Exception {
		givenSource(null);
		when(financeStatistics.eventFund(EVENT_ID)).thenReturn(Optional.empty());

		ExportedFile file = service.export(CLUB_ID, EVENT_ID, staffId, "xlsx");

		assertThat(ExportReader.sheets(file.content())).containsExactly("Tổng quan", "Điểm danh", "Việc theo tiểu ban");
		assertThat(ExportReader.table(file.content(), "Tổng quan")).contains(List.of("Số chỗ", "Không giới hạn"))
			.noneMatch(row -> row.getFirst().contains("quỹ"));
		verify(auditTrail, never()).record(any());
	}

	private void givenSource(Integer capacity) {
		when(eventQuery.sourceOf(any())).thenReturn(new EventReportSource(
			new EventReportSource.Registrations(capacity, 3, 1, 0, 2, 3),
			List.of(new EventReportSource.Subcommittee(logisticsId, "Hậu cần"),
				new EventReportSource.Subcommittee(mediaId, "Truyền thông")),
			List.of(new EventReportSource.CrewMember(leadId, null, "LEAD"),
				new EventReportSource.CrewMember(staffId, "Hậu cần", "MEMBER"))));
	}

	private static void assertError(ThrowingCallable call, ErrorCode code) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
			ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
	}

}
