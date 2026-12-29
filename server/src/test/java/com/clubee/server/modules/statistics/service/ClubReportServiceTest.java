package com.clubee.server.modules.statistics.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.modules.asset.api.AssetStatistics;
import com.clubee.server.modules.asset.api.AssetTotals;
import com.clubee.server.modules.attendance.api.AttendanceStatistics;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.attendance.api.SessionTally;
import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.event.api.EventStatistics;
import com.clubee.server.modules.event.api.EventStatusCount;
import com.clubee.server.modules.finance.api.ClubFinanceTotals;
import com.clubee.server.modules.finance.api.FinanceStatistics;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipCounts;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipStatistics;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.report.service.ReportPeriodService;
import com.clubee.server.modules.statistics.ExportReader;
import com.clubee.server.modules.statistics.dto.ClubReportResponse;
import com.clubee.server.modules.term.api.TermApi;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClubReportServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);

	private static final LocalDate TO = LocalDate.of(2026, 12, 31);

	private static final ReportPeriodQuery DECEMBER = new ReportPeriodQuery("MONTH", "2026-12", null, null);

	private static final ReportPeriodQuery BAD_PERIOD = new ReportPeriodQuery("YEAR", null, null, null);

	private final UUID presidentId = UUID.randomUUID();

	private final UUID memberId = UUID.randomUUID();

	private final UUID weeklyId = UUID.randomUUID();

	private final UUID departmentSessionId = UUID.randomUUID();

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private TermApi termApi;

	@Mock
	private MembershipStatistics membershipStatistics;

	@Mock
	private AttendanceStatistics attendanceStatistics;

	@Mock
	private EventStatistics eventStatistics;

	@Mock
	private FinanceStatistics financeStatistics;

	@Mock
	private AssetStatistics assetStatistics;

	@Mock
	private DepartmentQuery departments;

	private static final UUID MUSIC_ID = UUID.randomUUID();

	private ClubReportService service;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ClockConfig.ZONE);
		service = new ClubReportService(new StatisticsGate(clubQuery, membershipQuery, clubAccess),
			new ReportPeriodService(clubQuery, termApi, membershipQuery, clock), membershipStatistics,
			attendanceStatistics, eventStatistics, financeStatistics, assetStatistics, departments, new ReportExporter(), clock);
		when(clubQuery.find(CLUB_ID)).thenReturn(Optional.of(new ClubSnapshot(CLUB_ID, "CLB Guitar",
			LocalDate.of(2020, 9, 1), false)));
		when(clubQuery.financeSettingsOf(CLUB_ID)).thenReturn(new ClubFinanceSettings(200_000, 14, "09-01", "02-01",
			null));
		when(termApi.listByClub(CLUB_ID)).thenReturn(List.of());
		givenMember(presidentId, MemberStatus.ACTIVE);
		givenMember(memberId, MemberStatus.ACTIVE);
		when(clubAccess.can(CLUB_ID, presidentId, Permission.RPT_01, AccessScope.club())).thenReturn(true);
		when(membershipStatistics.countsOf(CLUB_ID, FROM, TO)).thenReturn(new MembershipCounts(2, 30, 1, 5, 3));
		when(attendanceStatistics.startedSessions(CLUB_ID, FROM, TO)).thenReturn(List.of(
			new SessionTally(departmentSessionId, "Tập văn nghệ", LocalDate.of(2026, 12, 11), MUSIC_ID, false,
				AttendanceTally.EMPTY),
			new SessionTally(weeklyId, "Sinh hoạt tuần", LocalDate.of(2026, 12, 2), null, true,
				AttendanceTally.of(4, 1, 2, 3))));
		when(departments.findAll(CLUB_ID)).thenReturn(List.of(new ClubDepartment(MUSIC_ID, "Âm nhạc", false)));
		when(eventStatistics.statusCounts(CLUB_ID, FROM, TO)).thenReturn(List.of(new EventStatusCount("ONGOING", 1),
			new EventStatusCount("CLOSED", 2)));
		when(financeStatistics.clubTotals(CLUB_ID, FROM, TO)).thenReturn(new ClubFinanceTotals(500_000, 700_000,
			-200_000, 900_000, 0));
		when(assetStatistics.totalsOf(CLUB_ID, FROM, TO)).thenReturn(new AssetTotals(4, 10, 2, 1, 0, 3_500_000, 3, 1,
			6, 2));
	}

	@Test
	void reportCombinesEverySource() {
		ClubReportResponse report = service.report(CLUB_ID, presidentId, DECEMBER);

		assertThat(report.club().name()).isEqualTo("CLB Guitar");
		assertThat(report.range()).isEqualTo(new ReportRange("Tháng 12/2026", FROM, TO));
		assertThat(report.members()).isEqualTo(new MembershipCounts(2, 30, 1, 5, 3));
		assertThat(report.attendance().overall()).isEqualTo(AttendanceTally.of(4, 1, 2, 3));
		assertThat(report.attendance().overall().rate()).isEqualTo(0.625);
		assertThat(report.attendance().sessions()).containsExactly(
			new ClubReportResponse.SessionRow(departmentSessionId, "Tập văn nghệ", LocalDate.of(2026, 12, 11), "Âm nhạc",
				false, AttendanceTally.EMPTY),
			new ClubReportResponse.SessionRow(weeklyId, "Sinh hoạt tuần", LocalDate.of(2026, 12, 2), null, true,
				AttendanceTally.of(4, 1, 2, 3)));
		assertThat(report.events().total()).isEqualTo(3);
		assertThat(report.events().byStatus()).extracting(EventStatusCount::status)
			.containsExactly("ONGOING", "CLOSED");
		assertThat(report.finance().net()).isEqualTo(-200_000);
		assertThat(report.assets().heldValue()).isEqualTo(3_500_000);
	}

	@Test
	void unknownClubComesBeforeEveryOtherError() {
		UUID missing = UUID.randomUUID();
		when(clubQuery.find(missing)).thenReturn(Optional.empty());

		assertError(() -> service.report(missing, presidentId, BAD_PERIOD), ErrorCode.CLUB_NOT_FOUND);
		assertError(() -> service.export(missing, presidentId, "docx", BAD_PERIOD), ErrorCode.CLUB_NOT_FOUND);
	}

	@Test
	void outsiderAndPendingApplicantAreNotMembers() {
		UUID pendingId = UUID.randomUUID();
		givenMember(pendingId, MemberStatus.PENDING);

		for (UUID accountId : List.of(UUID.randomUUID(), pendingId)) {
			assertError(() -> service.report(CLUB_ID, accountId, BAD_PERIOD), ErrorCode.NOT_A_MEMBER);
			assertError(() -> service.export(CLUB_ID, accountId, "docx", BAD_PERIOD), ErrorCode.NOT_A_MEMBER);
		}
	}

	@Test
	void memberWithoutPermissionIsForbiddenBeforeValidation() {
		assertError(() -> service.report(CLUB_ID, memberId, BAD_PERIOD), ErrorCode.FORBIDDEN);
		assertError(() -> service.export(CLUB_ID, memberId, "docx", BAD_PERIOD), ErrorCode.FORBIDDEN);
		verifyNoInteractions(membershipStatistics, attendanceStatistics, eventStatistics, financeStatistics,
			assetStatistics);
	}

	@Test
	void formatIsCheckedBeforePeriod() {
		assertFieldErrors(() -> service.export(CLUB_ID, presidentId, "docx", BAD_PERIOD), "format");
		assertFieldErrors(() -> service.export(CLUB_ID, presidentId, null, DECEMBER), "format");
		assertFieldErrors(() -> service.export(CLUB_ID, presidentId, "pdf", BAD_PERIOD), "period");
		assertFieldErrors(() -> service.report(CLUB_ID, presidentId, new ReportPeriodQuery("MONTH", "2020-01", null,
			null)), "key");
		assertFieldErrors(() -> service.report(CLUB_ID, presidentId, new ReportPeriodQuery("CUSTOM", null,
			"2026-12-10", "2026-12-01")), "to");
	}

	@Test
	void xlsxHoldsOverviewSessionsAndEvents() throws Exception {
		ExportedFile file = service.export(CLUB_ID, presidentId, "xlsx", DECEMBER);

		assertThat(file.fileName()).isEqualTo("bao-cao-clb-clb-guitar-2026-12-18.xlsx");
		assertThat(ExportReader.sheets(file.content())).containsExactly("Tổng quan", "Chuyên cần theo buổi",
			"Sự kiện");
		assertThat(ExportReader.heading(file.content(), "Tổng quan")).containsExactly("Báo cáo CLB CLB Guitar",
			"Kỳ Tháng 12/2026 (01/12/2026 – 31/12/2026)");
		assertThat(ExportReader.table(file.content(), "Tổng quan")).containsExactly(List.of("Chỉ số", "Giá trị"),
			List.of("Thử việc", "2"), List.of("Chính thức", "30"), List.of("Tạm nghỉ", "1"),
			List.of("Vào trong kỳ", "5"), List.of("Rời trong kỳ", "3"), List.of("Chuyên cần chung", "63%"),
			List.of("Số sự kiện", "3"), List.of("Tổng thu", "500000"), List.of("Tổng chi", "700000"),
			List.of("Chênh lệch", "-200000"), List.of("Số dư Quỹ chung", "900000"),
			List.of("Số dư quỹ sự kiện", "0"), List.of("Số tài sản", "4"),
			List.of("Chiếc tốt, hỏng, mất, đã thanh lý", "10, 2, 1, 0"),
			List.of("Giá trị tài sản còn giữ", "3500000"), List.of("Chiếc đang cho mượn", "3"),
			List.of("Lượt mượn quá hạn", "1"), List.of("Lượt cho mượn trong kỳ", "6"),
			List.of("Sự cố trong kỳ", "2"));
		assertThat(ExportReader.table(file.content(), "Chuyên cần theo buổi")).containsExactly(
			List.of("Buổi", "Ngày", "Ban", "Đã chốt", "Có mặt", "Đi muộn", "Có phép", "Vắng", "Tỉ lệ chuyên cần"),
			List.of("Tập văn nghệ", "11/12/2026", "Âm nhạc", "Chưa", "0", "0", "0", "0", "—"),
			List.of("Sinh hoạt tuần", "02/12/2026", "Toàn CLB", "Có", "4", "1", "2", "3", "63%"));
		assertThat(ExportReader.table(file.content(), "Sự kiện")).containsExactly(
			List.of("Trạng thái", "Số sự kiện"), List.of("Đang diễn ra", "1"), List.of("Đã đóng", "2"));
	}

	@Test
	void pdfIsWrittenToo() {
		ExportedFile file = service.export(CLUB_ID, presidentId, "pdf", DECEMBER);

		assertThat(file.fileName()).isEqualTo("bao-cao-clb-clb-guitar-2026-12-18.pdf");
		assertThat(new String(file.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
	}

	private void givenMember(UUID accountId, MemberStatus status) {
		when(membershipQuery.findCurrent(CLUB_ID, accountId)).thenReturn(Optional.of(new MembershipView(
			UUID.randomUUID(), CLUB_ID, accountId, status, LocalDate.of(2026, 1, 1))));
	}

	private static void assertError(ThrowingCallable call, ErrorCode code) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(code);
	}

	private static void assertFieldErrors(ThrowingCallable call, String... fields) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, ex -> {
			assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
			assertThat(ex.getFieldErrorKeys()).containsOnlyKeys(fields);
		});
	}

}
