package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ExportedSheet;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.attendance.dto.AttendanceAbsenceNoteResponse;
import com.clubee.server.modules.attendance.dto.AttendanceActivityRefResponse;
import com.clubee.server.modules.attendance.dto.AttendanceChangeResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCountsResponse;
import com.clubee.server.modules.attendance.dto.AttendancePersonRef;
import com.clubee.server.modules.attendance.dto.AttendanceRecordDetailResponse;
import com.clubee.server.modules.attendance.dto.AttendanceRowResponse;
import com.clubee.server.modules.attendance.dto.AttendanceSheetResponse;
import com.clubee.server.modules.attendance.entity.EventGuestCheckIn;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.EventGuestCheckInRepository;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.event.api.EventAttendanceInfo;
import com.clubee.server.modules.event.api.EventAttendanceQuery;
import com.clubee.server.modules.event.api.EventGuestSummary;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.Standings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AttendanceExportServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID EVENT_ID = UUID.randomUUID();

	private static final UUID SESSION_ID = UUID.randomUUID();

	private static final UUID ACTOR_ID = UUID.randomUUID();

	private static final AttendancePersonRef ACTOR = new AttendancePersonRef(ACTOR_ID, "Đỗ Thị Bình");

	private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

	private static final Instant START = Instant.parse("2026-12-21T12:00:00Z");

	private static final Instant CLOSED_AT = START.plus(Duration.ofHours(3));

	@Mock
	private SessionAttendanceService sessionAttendance;

	@Mock
	private EventAttendanceService eventAttendance;

	@Mock
	private EventAttendanceQuery eventQuery;

	@Mock
	private EventGuestCheckInRepository guestCheckInRepository;

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private SessionGuard guard;

	@Mock
	private AuditTrail auditTrail;

	private AttendanceExportService service;

	private Session session;

	@BeforeEach
	void setUp() {
		service = new AttendanceExportService(sessionAttendance, eventAttendance, eventQuery, guestCheckInRepository,
			clubQuery, guard, auditTrail, new ReportExporter(), Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh")));
		session = Session.create(CLUB_ID, SessionScopeType.CLUB, null, null, "Sinh hoạt tuần 51", "", START,
			START.plus(Duration.ofHours(2)), "Phòng A1", null, null, ACTOR_ID);
		ReflectionTestUtils.setField(session, "id", SESSION_ID);
		lenient().when(sessionAttendance.requireSheetSession(CLUB_ID, SESSION_ID, ACTOR_ID)).thenReturn(session);
		lenient().when(clubQuery.find(CLUB_ID)).thenReturn(Optional.of(
			new ClubSnapshot(CLUB_ID, "CLB Guitar", LocalDate.of(2020, 1, 1), false)));
		lenient().when(guard.personRefsOf(Set.of(ACTOR_ID))).thenReturn(Map.of(ACTOR_ID, ACTOR));
	}

	@Test
	void closedSessionListsEveryoneWithNotesAndIsLogged() throws Exception {
		when(guard.viewerOf(CLUB_ID, ACTOR_ID)).thenReturn(new SessionViewer(ACTOR_ID, Standings.of(CLUB_ID, Permission.ATT_08)));
		when(sessionAttendance.fullSheet(session, ACTOR_ID)).thenReturn(sessionSheet(CLOSED_AT,
			row("Lê An", false, record("PRESENT", "QR", false), null),
			row("Nguyễn Bảo", true, record("LATE", "MANUAL", true), null),
			row("Phạm Cường", false, record("EXCUSED", "MANUAL", false), "APPROVED"),
			row("Trần Dung", false, record("ABSENT", "MANUAL", false), "PENDING")));

		ExportedFile file = service.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, "xlsx", "ALL");

		assertThat(file.fileName()).isEqualTo("diem-danh-sinh-hoat-tuan-51-2026-12-22.xlsx");
		ExportedSheet sheet = ExportedSheet.read(file.content());
		assertThat(sheet.name()).isEqualTo("Điểm danh");
		assertThat(sheet.heading()).containsExactly(
			"Danh sách điểm danh: Sinh hoạt tuần 51",
			"Đã chốt lúc 22:00 21/12/2026 bởi Đỗ Thị Bình",
			"CLB: CLB Guitar",
			"Thời gian: 19:00 – 21:00, 21/12/2026",
			"Địa điểm: Phòng A1",
			"Lọc: Tất cả (4 người)",
			"Người xuất: Đỗ Thị Bình, lúc 17:00 22/12/2026");
		assertThat(sheet.header()).containsExactly(
			"STT", "Họ tên", "Ban", "Trạng thái", "Thời điểm ghi nhận", "Phương thức", "Ghi chú");
		assertThat(sheet.widths().getFirst()).isEqualTo(6);
		assertThat(sheet.rows()).containsExactly(
			List.of("1", "Lê An", "", "Có mặt", "19:05 21/12/2026", "Quét mã QR", ""),
			List.of("2", "Nguyễn Bảo", "", "Đi muộn", "19:05 21/12/2026", "Ghi tay bởi Đỗ Thị Bình",
				"Người phát sinh; Đã sửa sau khi chốt"),
			List.of("3", "Phạm Cường", "", "Vắng có phép", "19:05 21/12/2026", "Ghi tay bởi Đỗ Thị Bình",
				"Có đơn xin phép đã duyệt"),
			List.of("4", "Trần Dung", "", "Vắng không phép", "19:05 21/12/2026", "Ghi tay bởi Đỗ Thị Bình", ""));

		AuditRecord logged = logged();
		assertThat(logged.clubId()).isEqualTo(CLUB_ID);
		assertThat(logged.actorId()).isEqualTo(ACTOR_ID);
		assertThat(logged.action()).isEqualTo("EXPORT_ATTENDANCE");
		assertThat(logged.objectType()).isEqualTo(AuditObjectType.ATTENDANCE);
		assertThat(logged.objectId()).isEqualTo(SESSION_ID.toString());
		assertThat(logged.objectLabel()).isEqualTo("Điểm danh Sinh hoạt tuần 51");
		assertThat(logged.before()).isNull();
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("format", "XLSX");
		after.put("filters", "Tất cả");
		after.put("rows", 4);
		after.put("studentIds", false);
		assertThat(logged.after()).containsExactlyEntriesOf(after);
	}

	@Test
	void openSessionWarnsAndFiltersKeepTheirOwnStatuses() throws Exception {
		when(guard.viewerOf(CLUB_ID, ACTOR_ID)).thenReturn(new SessionViewer(ACTOR_ID, Standings.of(CLUB_ID, Permission.ATT_08)));
		when(sessionAttendance.fullSheet(session, ACTOR_ID)).thenReturn(sessionSheet(null,
			row("Lê An", false, record("PRESENT", "QR", false), null),
			row("Nguyễn Bảo", false, record("LATE", "QR", false), null),
			row("Phạm Cường", false, record("EXCUSED", "MANUAL", false), null),
			row("Trần Dung", false, record("ABSENT", "MANUAL", false), null),
			row("Vũ Giang", false, null, null)));

		ExportedFile present = service.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, "xlsx", "PRESENT");
		ExportedFile absent = service.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, "xlsx", "ABSENT");
		ExportedFile all = service.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, "xlsx", "ALL");

		assertThat(present.fileName()).startsWith("diem-danh-sinh-hoat-tuan-51-co-mat-");
		assertThat(namesIn(present)).containsExactly("Lê An", "Nguyễn Bảo");
		assertThat(ExportedSheet.read(present.content()).heading())
			.contains("CHƯA CHỐT: danh sách có thể còn thay đổi.", "Lọc: Có mặt (gồm đi muộn) (2 người)");
		assertThat(absent.fileName()).startsWith("diem-danh-sinh-hoat-tuan-51-vang-");
		assertThat(namesIn(absent)).containsExactly("Phạm Cường", "Trần Dung");
		assertThat(ExportedSheet.read(absent.content()).heading())
			.contains("Lọc: Vắng (có phép và không phép) (2 người)");
		assertThat(ExportedSheet.read(all.content()).rows().getLast())
			.containsExactly("5", "Vũ Giang", "", "Chưa điểm danh", "", "", "");
	}

	@Test
	void sessionExportChecksTheRightBeforeTheRequest() {
		when(guard.viewerOf(CLUB_ID, ACTOR_ID))
			.thenReturn(new SessionViewer(ACTOR_ID, Standings.member(CLUB_ID, MemberStatus.ACTIVE)));
		assertThatThrownBy(() -> service.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, "doc", "SOME"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
				assertThat(ex.getDetailKey()).isEqualTo("error.attendance.forbidden.sessionExport");
			});

		when(guard.viewerOf(CLUB_ID, ACTOR_ID)).thenReturn(new SessionViewer(ACTOR_ID, Standings.of(CLUB_ID, Permission.ATT_08)));
		assertInvalid(() -> service.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, "doc", "SOME"), "format", "status");
		assertInvalid(() -> service.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, null, "ALL"), "format");
		assertInvalid(() -> service.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, "pdf", "LATE"), "status");
		verify(sessionAttendance, never()).fullSheet(any(), any());
		verifyNoInteractions(auditTrail);
	}

	@Test
	void eventDayListsMembersThenGuests() throws Exception {
		EventAttendanceInfo event = event("Hội trường B");
		when(eventAttendance.requireEventForOrganizer(CLUB_ID, EVENT_ID, ACTOR_ID)).thenReturn(event);
		when(eventQuery.canExport(CLUB_ID, EVENT_ID, ACTOR_ID)).thenReturn(true);
		when(eventAttendance.fullSheet(event, ACTOR_ID, "2026-12-22")).thenReturn(eventSheet(CLOSED_AT,
			List.of("2026-12-21", "2026-12-22"), row("Vũ Giang", false, record("PRESENT", "QR", false), null)));
		EventGuestSummary arrived = guest("Trịnh Hà", true);
		EventGuestSummary missing = guest("Đào Khoa", true);
		EventGuestSummary waiting = guest("Bùi Chờ", false);
		EventGuestSummary lostSeat = guest("Hoàng Lan", false);
		when(eventQuery.listGuestRegistrations(EVENT_ID)).thenReturn(List.of(arrived, missing, waiting, lostSeat));
		LocalDate day = LocalDate.of(2026, 12, 22);
		when(guestCheckInRepository.findByEventIdAndDayDate(EVENT_ID, day)).thenReturn(List.of(
			EventGuestCheckIn.of(EVENT_ID, CLUB_ID, day, arrived.registrationId(), ACTOR_ID, NOW),
			EventGuestCheckIn.of(EVENT_ID, CLUB_ID, day, lostSeat.registrationId(), ACTOR_ID, NOW)));

		ExportedFile file = service.exportEvent(CLUB_ID, EVENT_ID, ACTOR_ID, "2026-12-22", "xlsx", "ALL");

		assertThat(file.fileName()).isEqualTo("diem-danh-dem-nhac-ngay-2026-12-22-2026-12-22.xlsx");
		ExportedSheet sheet = ExportedSheet.read(file.content());
		assertThat(sheet.name()).isEqualTo("Ngày 22-12-2026");
		assertThat(sheet.heading()).contains(
			"CLB: CLB Guitar",
			"Thời gian sự kiện: 19:00 21/12/2026 – 21:00 22/12/2026",
			"Ngày điểm danh: 22/12/2026 (ngày 2/2)",
			"Địa điểm: Hội trường B",
			"Lọc: Tất cả (4 người)");
		assertThat(sheet.rows()).containsExactly(
			List.of("1", "Vũ Giang", "", "Có mặt", "19:05 21/12/2026", "Quét mã QR", ""),
			List.of("2", "Đào Khoa", "", "Vắng không phép", "", "", "Khách mời"),
			List.of("3", "Hoàng Lan", "", "Có mặt", "17:00 22/12/2026", "Ban tổ chức ghi theo mã tham dự", "Khách mời"),
			List.of("4", "Trịnh Hà", "", "Có mặt", "17:00 22/12/2026", "Ban tổ chức ghi theo mã tham dự", "Khách mời"));
		AuditRecord logged = logged();
		assertThat(logged.objectId()).isEqualTo(EVENT_ID.toString());
		assertThat(logged.objectLabel()).isEqualTo("Điểm danh Đêm nhạc ngày 22/12/2026");
	}

	@Test
	void singleDayEventHasNoDayLineAndOpenDayLeavesGuestsUnmarked() throws Exception {
		EventAttendanceInfo event = event(null);
		when(eventAttendance.requireEventForOrganizer(CLUB_ID, EVENT_ID, ACTOR_ID)).thenReturn(event);
		when(eventQuery.canExport(CLUB_ID, EVENT_ID, ACTOR_ID)).thenReturn(true);
		when(eventAttendance.fullSheet(event, ACTOR_ID, null)).thenReturn(eventSheet(null, List.of("2026-12-22")));
		when(eventQuery.listGuestRegistrations(EVENT_ID)).thenReturn(List.of(guest("Trịnh Hà", true)));
		when(guestCheckInRepository.findByEventIdAndDayDate(any(), any())).thenReturn(List.of());

		ExportedSheet sheet = ExportedSheet.read(
			service.exportEvent(CLUB_ID, EVENT_ID, ACTOR_ID, null, "xlsx", "ALL").content());

		assertThat(sheet.heading()).contains("Địa điểm: Chưa có").noneMatch(line -> line.startsWith("Ngày điểm danh"));
		assertThat(sheet.rows()).containsExactly(
			List.of("1", "Trịnh Hà", "", "Chưa điểm danh", "", "", "Khách mời"));
	}

	@Test
	void eventExportIsForTheBoardAndTheEventLead() {
		EventAttendanceInfo event = event("Hội trường B");
		when(eventAttendance.requireEventForOrganizer(CLUB_ID, EVENT_ID, ACTOR_ID)).thenReturn(event);
		assertThatThrownBy(() -> service.exportEvent(CLUB_ID, EVENT_ID, ACTOR_ID, "x", "doc", "SOME"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
				assertThat(ex.getDetailKey()).isEqualTo("error.attendance.forbidden.eventExport");
			});

		when(eventQuery.canExport(CLUB_ID, EVENT_ID, ACTOR_ID)).thenReturn(true);
		assertInvalid(() -> service.exportEvent(CLUB_ID, EVENT_ID, ACTOR_ID, "x", "doc", "SOME"), "format", "status");
		verify(eventAttendance, never()).fullSheet(any(), any(), any());
		verifyNoInteractions(auditTrail);
	}

	@Test
	void failedFileLeavesNoLog() {
		ReportExporter broken = mock(ReportExporter.class);
		when(broken.export(any(), any(), any())).thenThrow(new IllegalStateException("disk full"));
		when(guard.viewerOf(CLUB_ID, ACTOR_ID)).thenReturn(new SessionViewer(ACTOR_ID, Standings.of(CLUB_ID, Permission.ATT_08)));
		when(sessionAttendance.fullSheet(session, ACTOR_ID)).thenReturn(sessionSheet(CLOSED_AT));
		AttendanceExportService failing = new AttendanceExportService(sessionAttendance, eventAttendance, eventQuery,
			guestCheckInRepository, clubQuery, guard, auditTrail, broken,
			Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh")));

		assertThatThrownBy(() -> failing.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, "xlsx", "ALL"))
			.isInstanceOf(IllegalStateException.class);
		verifyNoInteractions(auditTrail);
	}

	@Test
	void pdfCarriesTheSameHeadingAndRows() throws Exception {
		when(guard.viewerOf(CLUB_ID, ACTOR_ID)).thenReturn(new SessionViewer(ACTOR_ID, Standings.of(CLUB_ID, Permission.ATT_08)));
		when(sessionAttendance.fullSheet(session, ACTOR_ID)).thenReturn(sessionSheet(CLOSED_AT,
			row("Lê An", false, record("PRESENT", "QR", false), null)));

		ExportedFile file = service.exportSession(CLUB_ID, SESSION_ID, ACTOR_ID, "pdf", "PRESENT");

		assertThat(file.contentType()).isEqualTo("application/pdf");
		PdfReader reader = new PdfReader(file.content());
		try {
			assertThat(new PdfTextExtractor(reader).getTextFromPage(1)).contains("Sinh hoạt tuần 51",
				"Địa điểm: Phòng A1", "Lọc: Có mặt (gồm đi muộn) (1 người)", "Lê An", "Quét mã QR");
		}
		finally {
			reader.close();
		}
		assertThat(logged().after()).containsEntry("format", "PDF").containsEntry("filters", "Có mặt (gồm đi muộn)");
	}

	private AuditRecord logged() {
		ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.forClass(AuditRecord.class);
		verify(auditTrail).record(captor.capture());
		return captor.getValue();
	}

	private static List<String> namesIn(ExportedFile file) throws Exception {
		return ExportedSheet.read(file.content()).rows().stream().map(cells -> cells.get(1)).toList();
	}

	private static void assertInvalid(ThrowingCallable call, String... fields) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, ex -> {
			assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
			assertThat(ex.getFieldErrorKeys()).containsOnlyKeys(fields);
		});
	}

	private static AttendanceSheetResponse sessionSheet(Instant closedAt, AttendanceRowResponse... rows) {
		return sheet(new AttendanceActivityRefResponse("SESSION", SESSION_ID, "Sinh hoạt tuần 51"), null, List.of(),
			closedAt, rows);
	}

	private static AttendanceSheetResponse eventSheet(
			Instant closedAt, List<String> days, AttendanceRowResponse... rows) {
		return sheet(new AttendanceActivityRefResponse("EVENT", EVENT_ID, "Đêm nhạc"), "2026-12-22", days, closedAt,
			rows);
	}

	private static AttendanceSheetResponse sheet(AttendanceActivityRefResponse activity, String day, List<String> days,
			Instant closedAt, AttendanceRowResponse... rows) {
		return new AttendanceSheetResponse(activity, day, days, START, closedAt, closedAt == null ? null : ACTOR, null,
			null, new AttendanceCountsResponse(rows.length, 0, 0, 0, 0, 0, 0, 0), List.of("EXPORT"), 1,
			new PageResponse<>(List.of(rows), 0, Integer.MAX_VALUE, rows.length, 1));
	}

	private static AttendanceRowResponse row(
			String fullName, boolean extra, AttendanceRecordDetailResponse record, String absence) {
		return new AttendanceRowResponse(new AttendancePersonRef(UUID.randomUUID(), fullName), null, extra, record,
			absence == null ? null : new AttendanceAbsenceNoteResponse(absence, "Trùng lịch thi"));
	}

	private static AttendanceRecordDetailResponse record(String status, String method, boolean edited) {
		return new AttendanceRecordDetailResponse(status, method, START.plus(Duration.ofMinutes(5)), ACTOR,
			edited ? List.of(new AttendanceChangeResponse(ACTOR, NOW, "ABSENT", status, "Quên quét mã")) : List.of(),
				1);
	}

	private static EventAttendanceInfo event(String location) {
		return new EventAttendanceInfo(EVENT_ID, CLUB_ID, "CLB Guitar tên cũ", "Đêm nhạc", START,
			START.plus(Duration.ofHours(26)), location, "ENDED", false, false, true, ACTOR_ID);
	}

	private static EventGuestSummary guest(String fullName, boolean holdsSeat) {
		return new EventGuestSummary(UUID.randomUUID(), fullName, "khach@example.com", "0900000000", "MA-1",
			holdsSeat ? "CONFIRMED" : "WAITLISTED", holdsSeat);
	}

}
