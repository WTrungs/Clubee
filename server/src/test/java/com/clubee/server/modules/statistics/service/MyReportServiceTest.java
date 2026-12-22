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
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.api.ActivityType;
import com.clubee.server.modules.attendance.api.AttendanceEntry;
import com.clubee.server.modules.attendance.api.AttendanceHistory;
import com.clubee.server.modules.attendance.api.AttendanceStatistics;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.contribution.api.ContributionStatistics;
import com.clubee.server.modules.contribution.api.ContributionTotals;
import com.clubee.server.modules.contribution.api.SourcePoints;
import com.clubee.server.modules.finance.api.FinanceStatistics;
import com.clubee.server.modules.finance.api.PersonalDues;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.service.ReportPeriodService;
import com.clubee.server.modules.statistics.ExportReader;
import com.clubee.server.modules.statistics.dto.MyAttendancePageResponse;
import com.clubee.server.modules.statistics.dto.MyReportResponse;
import com.clubee.server.modules.task.api.TaskStatistics;
import com.clubee.server.modules.task.api.TaskTally;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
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
class MyReportServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final String CLUB = CLUB_ID.toString();

	private static final UUID ACCOUNT_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);

	private static final LocalDate TO = LocalDate.of(2026, 12, 31);

	private static final ReportPeriodQuery DECEMBER = new ReportPeriodQuery("MONTH", "2026-12", null, null);

	private static final ReportPeriodQuery BAD_PERIOD = new ReportPeriodQuery("YEAR", null, null, null);

	private final List<AttendanceEntry> entries = IntStream.rangeClosed(1, 25)
		.mapToObj(index -> new AttendanceEntry(UUID.randomUUID(), ActivityType.SESSION, UUID.randomUUID(),
			"Buổi " + index, TO.minusDays(index), index == 1 ? "LATE" : "PRESENT", "MANUAL", index == 1))
		.toList();

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private TermApi termApi;

	@Mock
	private AttendanceStatistics attendanceStatistics;

	@Mock
	private TaskStatistics taskStatistics;

	@Mock
	private FinanceStatistics financeStatistics;

	@Mock
	private ContributionStatistics contributionStatistics;

	@Mock
	private AccountDirectory accountDirectory;

	private MyReportService service;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ClockConfig.ZONE);
		service = new MyReportService(new StatisticsGate(clubQuery, membershipQuery, clubAccess),
			new ReportPeriodService(clubQuery, termApi, membershipQuery, clock), attendanceStatistics, taskStatistics,
			financeStatistics, contributionStatistics, accountDirectory, new ReportExporter(), clock);
		when(clubQuery.find(CLUB_ID)).thenReturn(Optional.of(new ClubSnapshot(CLUB_ID, "CLB Guitar",
			LocalDate.of(2020, 9, 1), false)));
		when(clubQuery.financeSettingsOf(CLUB_ID)).thenReturn(new ClubFinanceSettings(200_000, 14, "09-01", "02-01",
			null));
		when(termApi.listByClub(CLUB_ID)).thenReturn(List.of());
		when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID)).thenReturn(Optional.empty());
		when(membershipQuery.hasJoined(CLUB_ID, ACCOUNT_ID)).thenReturn(true);
		when(attendanceStatistics.tallyOf(CLUB_ID, ACCOUNT_ID, FROM, TO)).thenReturn(AttendanceTally.of(24, 1, 0, 0));
		when(attendanceStatistics.historyOf(CLUB_ID, ACCOUNT_ID, FROM, TO))
			.thenReturn(new AttendanceHistory(AttendanceTally.of(24, 1, 0, 0), entries));
		when(taskStatistics.tallyOf(CLUB_ID, ACCOUNT_ID, FROM, TO)).thenReturn(new TaskTally(3, 1, 2, 1));
		when(financeStatistics.duesOf(CLUB_ID, ACCOUNT_ID, FROM, TO)).thenReturn(List.of(new PersonalDues(
			UUID.randomUUID(), "Học kỳ 1", LocalDate.of(2026, 12, 20), 50_000, 30_000, "PARTIAL")));
		when(contributionStatistics.totalsOf(CLUB_ID, ACCOUNT_ID, FROM, TO)).thenReturn(new ContributionTotals(25,
			List.of(new SourcePoints("ATTENDANCE", "Điểm danh", 15, 3),
				new SourcePoints("EVENT_ROLE", "Vai trò BTC", 10, 1))));
		when(accountDirectory.namesOf(List.of(ACCOUNT_ID)))
			.thenReturn(Map.of(ACCOUNT_ID, new PersonName(ACCOUNT_ID, "Nguyễn Văn An")));
	}

	@Test
	void formerMemberStillSeesTheWholeReport() {
		MyReportResponse report = service.report(ACCOUNT_ID, CLUB, DECEMBER);

		assertThat(report.club().id()).isEqualTo(CLUB_ID);
		assertThat(report.range().label()).isEqualTo("Tháng 12/2026");
		assertThat(report.attendance()).isEqualTo(AttendanceTally.of(24, 1, 0, 0));
		assertThat(report.tasks()).isEqualTo(new TaskTally(3, 1, 2, 1));
		assertThat(report.dues()).extracting(PersonalDues::status).containsExactly("PARTIAL");
		assertThat(report.contribution()).isEqualTo(new MyReportResponse.Contribution(25, List.of(
			new MyReportResponse.SourceTotal("ATTENDANCE", 15, 3),
			new MyReportResponse.SourceTotal("EVENT_ROLE", 10, 1))));
	}

	@Test
	void attendancePagesRowsButTalliesTheWholePeriod() {
		MyAttendancePageResponse first = service.attendance(ACCOUNT_ID, CLUB, DECEMBER, 0, 20);
		assertThat(first.content()).hasSize(20);
		assertThat(first.totalElements()).isEqualTo(25);
		assertThat(first.totalPages()).isEqualTo(2);
		assertThat(first.tally().total()).isEqualTo(25);
		AttendanceEntry newest = entries.getFirst();
		assertThat(first.content().getFirst()).isEqualTo(new MyAttendancePageResponse.Row(newest.id(),
			new MyAttendancePageResponse.Activity(ActivityType.SESSION, newest.activityId(), "Buổi 1"), newest.date(),
			"LATE", "MANUAL", true));

		MyAttendancePageResponse second = service.attendance(ACCOUNT_ID, CLUB, DECEMBER, 1, 20);
		assertThat(second.content()).extracting(row -> row.activity().title())
			.containsExactly("Buổi 21", "Buổi 22", "Buổi 23", "Buổi 24", "Buổi 25");
		assertThat(second.tally()).isEqualTo(first.tally());
		assertThat(service.attendance(ACCOUNT_ID, CLUB, DECEMBER, 0, 1000).size()).isEqualTo(200);
	}

	@Test
	void clubTheCallerNeverJoinedIsNotAMemberError() {
		UUID otherClub = UUID.randomUUID();
		when(clubQuery.find(otherClub)).thenReturn(Optional.of(new ClubSnapshot(otherClub, "CLB Cờ vua",
			LocalDate.of(2021, 9, 1), false)));

		for (String clubId : new String[] {null, "", "clb-guitar", UUID.randomUUID().toString(),
			otherClub.toString()}) {
			assertError(() -> service.attendance(ACCOUNT_ID, clubId, BAD_PERIOD, 0, 20), ErrorCode.NOT_A_MEMBER);
			assertError(() -> service.report(ACCOUNT_ID, clubId, BAD_PERIOD), ErrorCode.NOT_A_MEMBER);
			assertError(() -> service.export(ACCOUNT_ID, clubId, "docx", BAD_PERIOD), ErrorCode.NOT_A_MEMBER);
		}
		verifyNoInteractions(attendanceStatistics, taskStatistics, financeStatistics, contributionStatistics);
	}

	@Test
	void formatIsCheckedBeforePeriod() {
		assertFieldErrors(() -> service.export(ACCOUNT_ID, CLUB, "docx", BAD_PERIOD), "format");
		assertFieldErrors(() -> service.export(ACCOUNT_ID, CLUB, "xlsx", BAD_PERIOD), "period");
		assertFieldErrors(() -> service.report(ACCOUNT_ID, CLUB, BAD_PERIOD), "period");
		assertFieldErrors(() -> service.attendance(ACCOUNT_ID, CLUB, new ReportPeriodQuery("CUSTOM", null, null, null),
			0, 20), "from", "to");
	}

	@Test
	void xlsxHoldsOverviewAndDues() throws Exception {
		ExportedFile file = service.export(ACCOUNT_ID, CLUB, "xlsx", DECEMBER);

		assertThat(file.fileName()).isEqualTo("bao-cao-ca-nhan-clb-guitar-2026-12-18.xlsx");
		assertThat(ExportReader.sheets(file.content())).containsExactly("Tổng quan", "Đóng quỹ");
		assertThat(ExportReader.heading(file.content(), "Tổng quan")).containsExactly(
			"Báo cáo cá nhân - Nguyễn Văn An", "CLB Guitar - kỳ Tháng 12/2026 (01/12/2026 – 31/12/2026)");
		assertThat(ExportReader.table(file.content(), "Tổng quan")).containsExactly(List.of("Chỉ số", "Giá trị"),
			List.of("Có mặt", "24"), List.of("Đi muộn", "1"), List.of("Vắng có phép", "0"),
			List.of("Vắng không phép", "0"), List.of("Tỉ lệ chuyên cần", "100%"), List.of("Việc xong đúng hạn", "3"),
			List.of("Việc xong trễ", "1"), List.of("Việc đang làm", "2"), List.of("Việc quá hạn", "1"),
			List.of("Điểm đóng góp trong kỳ", "25"), List.of("Điểm từ điểm danh", "15"),
			List.of("Điểm từ vai trò btc", "10"));
		assertThat(ExportReader.table(file.content(), "Đóng quỹ")).containsExactly(
			List.of("Đợt", "Hạn nộp", "Phải nộp", "Đã nộp"), List.of("Học kỳ 1", "20/12/2026", "50000", "30000"));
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
