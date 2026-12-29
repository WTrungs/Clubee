package com.clubee.server.modules.statistics.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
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
import com.clubee.server.modules.attendance.api.AttendanceStatistics;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.service.ReportPeriodService;
import com.clubee.server.modules.statistics.ExportReader;
import com.clubee.server.modules.statistics.dto.DepartmentReportResponse;
import com.clubee.server.modules.statistics.dto.ReportDepartmentResponse;
import com.clubee.server.modules.task.api.TaskStatistics;
import com.clubee.server.modules.task.api.TaskTally;
import com.clubee.server.modules.term.api.TermApi;
import java.nio.charset.StandardCharsets;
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
class DepartmentReportServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);

	private static final LocalDate TO = LocalDate.of(2026, 12, 31);

	private static final ReportPeriodQuery DECEMBER = new ReportPeriodQuery("MONTH", "2026-12", null, null);

	private static final ReportPeriodQuery BAD_PERIOD = new ReportPeriodQuery("YEAR", null, null, null);

	private static final DepartmentView CONTENT = new DepartmentView(UUID.randomUUID(), "Nội dung");

	private static final DepartmentView SUPPORT = new DepartmentView(UUID.randomUUID(), "Hậu cần");

	private final UUID headId = UUID.randomUUID();

	private final UUID viceId = UUID.randomUUID();

	private final UUID danhId = UUID.randomUUID();

	private final UUID anId = UUID.randomUUID();

	private final UUID presidentId = UUID.randomUUID();

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private DepartmentQuery departmentQuery;

	@Mock
	private TermApi termApi;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private TaskStatistics taskStatistics;

	@Mock
	private AttendanceStatistics attendanceStatistics;

	private final AuditTrail auditTrail = Mockito.mock(AuditTrail.class, Mockito.CALLS_REAL_METHODS);

	private DepartmentReportService service;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ClockConfig.ZONE);
		service = new DepartmentReportService(new StatisticsGate(clubQuery, membershipQuery, clubAccess), clubAccess,
			departmentQuery, new ReportPeriodService(clubQuery, termApi, membershipQuery, clock), membershipQuery,
			accountDirectory, taskStatistics, attendanceStatistics, new ReportExporter(), auditTrail, clock);
		when(clubQuery.find(CLUB_ID)).thenReturn(Optional.of(new ClubSnapshot(CLUB_ID, "CLB Guitar",
			LocalDate.of(2020, 9, 1), false)));
		when(clubQuery.financeSettingsOf(CLUB_ID)).thenReturn(new ClubFinanceSettings(200_000, 14, "09-01", "02-01",
			null));
		when(termApi.listByClub(CLUB_ID)).thenReturn(List.of());
		List<MembershipView> roster = List.of(member(danhId, MemberStatus.PROBATION, CONTENT.id()),
			member(anId, MemberStatus.ON_LEAVE, CONTENT.id()), member(viceId, MemberStatus.ACTIVE, CONTENT.id()),
			member(headId, MemberStatus.ACTIVE, CONTENT.id()), member(presidentId, MemberStatus.ACTIVE, null),
			member(UUID.randomUUID(), MemberStatus.ACTIVE, SUPPORT.id()));
		when(membershipQuery.findRosterByClub(CLUB_ID)).thenReturn(roster);
		roster.forEach(view -> when(membershipQuery.findCurrent(CLUB_ID, view.accountId()))
			.thenReturn(Optional.of(view)));
		when(departmentQuery.find(CLUB_ID, CONTENT.id())).thenReturn(Optional.of(CONTENT));
		when(departmentQuery.find(CLUB_ID, SUPPORT.id())).thenReturn(Optional.of(SUPPORT));
		when(departmentQuery.findActive(CLUB_ID)).thenReturn(List.of(SUPPORT, CONTENT));
		when(departmentQuery.leadsOf(CLUB_ID, CONTENT.id())).thenReturn(Map.of(headId, PositionRole.DEPARTMENT_HEAD,
			viceId, PositionRole.DEPARTMENT_VICE_HEAD));
		allow(presidentId, CONTENT, SUPPORT);
		allow(headId, CONTENT);
		List<UUID> members = List.of(danhId, anId, viceId, headId);
		when(accountDirectory.namesOf(members)).thenReturn(Map.of(danhId, new PersonName(danhId, "Đinh Danh"), anId,
			new PersonName(anId, "Ân Văn An"), viceId, new PersonName(viceId, "Vũ Phó"), headId,
			new PersonName(headId, "Yên Trưởng")));
		TaskTally none = new TaskTally(0, 0, 0, 0);
		when(taskStatistics.talliesOf(CLUB_ID, members, FROM, TO)).thenReturn(Map.of(danhId, none, anId, none, viceId,
			none, headId, new TaskTally(3, 1, 2, 1)));
		when(attendanceStatistics.talliesOf(CLUB_ID, members, FROM, TO)).thenReturn(Map.of(danhId,
			AttendanceTally.EMPTY, anId, AttendanceTally.EMPTY, viceId, AttendanceTally.EMPTY, headId,
			AttendanceTally.of(4, 1, 2, 3)));
	}

	@Test
	void optionsAreTheDepartmentsTheViewerMayRead() {
		ReportDepartmentResponse content = new ReportDepartmentResponse(CONTENT.id(), "Nội dung");
		assertThat(service.departments(CLUB_ID, presidentId))
			.containsExactly(new ReportDepartmentResponse(SUPPORT.id(), "Hậu cần"), content);
		assertThat(service.departments(CLUB_ID, headId)).containsExactly(content);
		assertThat(service.departments(CLUB_ID, danhId)).isEmpty();
		assertThat(error(() -> service.departments(CLUB_ID, UUID.randomUUID())).getErrorCode())
			.isEqualTo(ErrorCode.NOT_A_MEMBER);
		assertThat(error(() -> service.departments(UUID.randomUUID(), presidentId)).getErrorCode())
			.isEqualTo(ErrorCode.CLUB_NOT_FOUND);
	}

	@Test
	void leadsComeFirstThenVietnameseNames() {
		DepartmentReportResponse report = service.report(CLUB_ID, CONTENT.id(), headId, DECEMBER);

		assertThat(report.department()).isEqualTo(new ReportDepartmentResponse(CONTENT.id(), "Nội dung"));
		assertThat(report.range().from()).isEqualTo(FROM);
		assertThat(report.rows()).extracting(row -> row.person().fullName())
			.containsExactly("Yên Trưởng", "Vũ Phó", "Ân Văn An", "Đinh Danh");
		assertThat(report.rows()).extracting(DepartmentReportResponse.Row::positionTitle)
			.containsExactly("Trưởng ban", "Phó ban", null, null);
		assertThat(report.rows()).extracting(DepartmentReportResponse.Row::status).containsExactly(
			MemberStatus.ACTIVE, MemberStatus.ACTIVE, MemberStatus.ON_LEAVE, MemberStatus.PROBATION);
		assertThat(report.rows().getFirst().tasks()).isEqualTo(new TaskTally(3, 1, 2, 1));
		assertThat(report.rows().getFirst().attendance()).isEqualTo(AttendanceTally.of(4, 1, 2, 3));
	}

	@Test
	void talliesAreReadOnceForTheWholeDepartment() {
		service.report(CLUB_ID, CONTENT.id(), presidentId, DECEMBER);

		verify(taskStatistics).talliesOf(any(), any(), any(), any());
		verify(attendanceStatistics).talliesOf(any(), any(), any(), any());
		verify(taskStatistics, never()).tallyOf(any(), any(), any(), any());
		verify(attendanceStatistics, never()).tallyOf(any(), any(), any(), any());
	}

	@Test
	void errorsFollowTheAgreedOrder() {
		UUID outsider = UUID.randomUUID();
		UUID unknown = UUID.randomUUID();
		assertThat(exportError(unknown, unknown, outsider, "docx").getErrorCode()).isEqualTo(ErrorCode.CLUB_NOT_FOUND);
		assertThat(exportError(CLUB_ID, unknown, outsider, "docx").getErrorCode()).isEqualTo(ErrorCode.NOT_A_MEMBER);
		assertThat(exportError(CLUB_ID, unknown, danhId, "docx").getErrorCode())
			.isEqualTo(ErrorCode.DEPARTMENT_NOT_FOUND);
		BusinessException refused = exportError(CLUB_ID, SUPPORT.id(), headId, "docx");
		assertThat(refused.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
		assertThat(refused.getDetailKey()).isEqualTo("error.report.forbidden.department");
		assertThat(exportError(CLUB_ID, CONTENT.id(), headId, "docx").getFieldErrorKeys()).containsOnlyKeys("format");
		assertThat(exportError(CLUB_ID, CONTENT.id(), headId, "xlsx").getFieldErrorKeys()).containsOnlyKeys("period");

		assertThat(reportError(unknown, unknown, outsider).getErrorCode()).isEqualTo(ErrorCode.CLUB_NOT_FOUND);
		assertThat(reportError(CLUB_ID, unknown, outsider).getErrorCode()).isEqualTo(ErrorCode.NOT_A_MEMBER);
		assertThat(reportError(CLUB_ID, unknown, danhId).getErrorCode()).isEqualTo(ErrorCode.DEPARTMENT_NOT_FOUND);
		assertThat(reportError(CLUB_ID, CONTENT.id(), danhId).getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
		assertThat(reportError(CLUB_ID, CONTENT.id(), headId).getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
		verify(auditTrail, never()).record(any());
		verifyNoInteractions(taskStatistics, attendanceStatistics);
	}

	@Test
	void exportWritesOneRowPerMemberAndAnAuditRecord() throws Exception {
		ExportedFile file = service.export(CLUB_ID, CONTENT.id(), headId, "xlsx", DECEMBER);

		assertThat(file.fileName()).isEqualTo("bao-cao-ban-noi-dung-2026-12-18.xlsx");
		assertThat(ExportReader.sheets(file.content())).containsExactly("Thành viên");
		List<String> heading = ExportReader.heading(file.content(), "Thành viên");
		assertThat(heading.getFirst()).isEqualTo("Báo cáo Ban Nội dung - CLB Guitar");
		assertThat(heading.getLast()).startsWith("Kỳ ").endsWith("(01/12/2026 – 31/12/2026)");
		assertThat(ExportReader.table(file.content(), "Thành viên")).containsExactly(
			List.of("Họ tên", "Trạng thái", "Chức vụ", "Xong đúng hạn", "Xong trễ", "Đang làm", "Quá hạn", "Có mặt",
				"Đi muộn", "Có phép", "Vắng", "Tỉ lệ chuyên cần"),
			List.of("Yên Trưởng", "Chính thức", "Trưởng ban", "3", "1", "2", "1", "4", "1", "2", "3", "63%"),
			List.of("Vũ Phó", "Chính thức", "Phó ban", "0", "0", "0", "0", "0", "0", "0", "0", "—"),
			List.of("Ân Văn An", "Tạm nghỉ", "", "0", "0", "0", "0", "0", "0", "0", "0", "—"),
			List.of("Đinh Danh", "Thử việc", "", "0", "0", "0", "0", "0", "0", "0", "0", "—"));
		ArgumentCaptor<AuditRecord> audit = ArgumentCaptor.forClass(AuditRecord.class);
		verify(auditTrail).record(audit.capture());
		assertThat(audit.getValue().clubId()).isEqualTo(CLUB_ID);
		assertThat(audit.getValue().actorId()).isEqualTo(headId);
		assertThat(audit.getValue().action()).isEqualTo(AuditTrail.EXPORT_REPORT);
		assertThat(audit.getValue().after()).isEqualTo(Map.of("report", "Báo cáo Ban Nội dung", "format",
			ExportFormat.XLSX.name(), "rows", 4L));
	}

	@Test
	void emptyDepartmentStillExports() throws Exception {
		when(membershipQuery.findRosterByClub(CLUB_ID)).thenReturn(List.of());

		ExportedFile file = service.export(CLUB_ID, CONTENT.id(), presidentId, "pdf", DECEMBER);

		assertThat(file.fileName()).isEqualTo("bao-cao-ban-noi-dung-2026-12-18.pdf");
		assertThat(new String(file.content(), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
	}

	private BusinessException exportError(UUID clubId, UUID departmentId, UUID accountId, String format) {
		return error(() -> service.export(clubId, departmentId, accountId, format, BAD_PERIOD));
	}

	private BusinessException reportError(UUID clubId, UUID departmentId, UUID accountId) {
		return error(() -> service.report(clubId, departmentId, accountId, BAD_PERIOD));
	}

	private static BusinessException error(ThrowingCallable call) {
		return catchThrowableOfType(BusinessException.class, call);
	}

	private void allow(UUID accountId, DepartmentView... departments) {
		for (DepartmentView department : departments) {
			when(clubAccess.can(CLUB_ID, accountId, Permission.RPT_02, AccessScope.department(department.id())))
				.thenReturn(true);
		}
	}

	private static MembershipView member(UUID accountId, MemberStatus status, UUID departmentId) {
		return new MembershipView(UUID.randomUUID(), CLUB_ID, accountId, status, LocalDate.of(2026, 9, 1),
			departmentId);
	}

}
