package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.asset.dto.ApproveLoanRequest;
import com.clubee.server.modules.asset.dto.AssetDetailResponse;
import com.clubee.server.modules.asset.dto.AssetLoanResponse;
import com.clubee.server.modules.asset.dto.AssetQuantitiesDto;
import com.clubee.server.modules.asset.dto.CreateAssetRequest;
import com.clubee.server.modules.asset.dto.CreateLoanRequest;
import com.clubee.server.modules.asset.service.AssetIncidentService;
import com.clubee.server.modules.asset.service.AssetLoanService;
import com.clubee.server.modules.asset.service.AssetService;
import com.clubee.server.modules.attendance.dto.CloseAttendanceRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionRequest;
import com.clubee.server.modules.attendance.dto.MarkAttendanceRequest;
import com.clubee.server.modules.attendance.service.EventAttendanceService;
import com.clubee.server.modules.attendance.service.SessionAttendanceService;
import com.clubee.server.modules.attendance.service.SessionQrService;
import com.clubee.server.modules.attendance.service.SessionService;
import com.clubee.server.modules.document.dto.DocumentDetailResponse;
import com.clubee.server.modules.document.dto.HideDocumentRequest;
import com.clubee.server.modules.document.service.DocumentService;
import com.clubee.server.modules.event.dto.CreateEventRequest;
import com.clubee.server.modules.event.service.EventService;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.statistics.service.EventReportService;
import com.clubee.server.modules.task.dto.CreateTaskRequest;
import com.clubee.server.modules.task.service.TaskService;
import com.clubee.server.modules.task.service.TaskWorkloadService;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;

@SpringBootTest
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class, TestClubs.class})
class FineGrainedPermissionIT {

	private static final byte[] PDF = "%PDF-1.7 noi dung".getBytes(StandardCharsets.UTF_8);

	@Autowired
	private TestClubs clubs;

	@Autowired
	private AssetService assets;

	@Autowired
	private AssetLoanService loans;

	@Autowired
	private AssetIncidentService incidents;

	@Autowired
	private SessionService sessions;

	@Autowired
	private SessionAttendanceService attendance;

	@Autowired
	private SessionQrService codes;

	@Autowired
	private DocumentService documents;

	@Autowired
	private TaskService tasks;

	@Autowired
	private TaskWorkloadService workloads;

	@Autowired
	private EventService events;

	@Autowired
	private EventAttendanceService eventAttendance;

	@Autowired
	private EventReportService eventReports;

	private UUID presidentId;

	private UUID clubId;

	@BeforeEach
	void setUp() {
		presidentId = clubs.account("Lê Chủ Nhiệm");
		clubId = clubs.club(presidentId);
	}

	@Test
	void eachAssetPermissionOpensOnlyItsOwnStep() {
		UUID borrowerId = clubs.member(clubId, "Người Mượn");
		UUID approverId = holderOf(Permission.AST_02, Permission.AST_05);
		UUID receiverId = holderOf(Permission.AST_03, Permission.AST_05);
		UUID keeperId = holderOf(Permission.AST_04);
		AssetDetailResponse speaker = assets.create(clubId, presidentId, asset());
		AssetLoanResponse requested = loans.requestLoan(clubId, speaker.id(), borrowerId, new CreateLoanRequest(1,
			"Mượn tập văn nghệ", clubs.today(), clubs.today().plusDays(2), null, null));

		assertThat(loans.get(clubId, requested.id(), approverId).allowedActions()).containsExactly("APPROVE", "REJECT");
		assertThat(loans.get(clubId, requested.id(), receiverId).allowedActions()).isEmpty();
		assertDenied(() -> loans.get(clubId, requested.id(), keeperId), ErrorCode.LOAN_NOT_FOUND);
		assertForbidden(() -> loans.approve(clubId, requested.id(), receiverId,
			new ApproveLoanRequest(requested.version(), false)));
		assertForbidden(() -> assets.create(clubId, approverId, asset()));
		assertForbidden(() -> incidents.list(clubId, approverId, null, 0, 20));
		assertThat(incidents.list(clubId, keeperId, null, 0, 20).content()).isEmpty();
		assertThat(assets.get(clubId, speaker.id(), keeperId).allowedActions())
			.containsExactlyInAnyOrder("REQUEST_LOAN", "RECORD_INCIDENT");

		AssetLoanResponse lent = loans.approve(clubId, requested.id(), approverId,
			new ApproveLoanRequest(requested.version(), false));

		assertThat(lent.allowedActions()).isEmpty();
		assertThat(loans.get(clubId, requested.id(), receiverId).allowedActions()).containsExactly("RECEIVE_RETURN");
	}

	@Test
	void eachAttendancePermissionOpensOnlyItsOwnStep() {
		Instant start = Instant.now().plus(Duration.ofMinutes(5));
		UUID sessionId = sessions.create(clubId, presidentId, new CreateSessionRequest("CLUB", null, "Sinh hoạt tuần", "",
			start, start.plus(Duration.ofHours(1)), "Phòng B2", null, null)).id();
		UUID creatorOnlyId = holderOf(Permission.ATT_01);
		UUID editorId = holderOf(Permission.ATT_02);
		UUID qrId = holderOf(Permission.ATT_04);
		UUID markerId = holderOf(Permission.ATT_05);
		UUID closerId = holderOf(Permission.ATT_06);

		assertThat(sessions.get(clubId, sessionId, creatorOnlyId).allowedActions()).containsExactly("REQUEST_ABSENCE");
		assertThat(sessions.get(clubId, sessionId, editorId).allowedActions()).contains("EDIT", "CANCEL");
		assertThat(sessions.get(clubId, sessionId, markerId).allowedActions()).doesNotContain("EDIT", "CANCEL");
		assertThat(sheetActions(sessionId, editorId)).isEmpty();
		assertThat(sheetActions(sessionId, qrId)).containsExactly("SHOW_QR");
		assertThat(sheetActions(sessionId, markerId)).containsExactly("MARK");
		assertThat(sheetActions(sessionId, closerId)).containsExactly("CLOSE");
		assertThat(sheetActions(sessionId, presidentId)).containsExactly("MARK", "SHOW_QR", "CLOSE", "EXPORT");

		assertForbidden(() -> attendance.getSheet(clubId, sessionId, creatorOnlyId, null, null, 0, 20));
		assertForbidden(() -> codes.currentCode(clubId, sessionId, markerId));
		assertForbidden(() -> attendance.markOrEdit(clubId, sessionId, presidentId, qrId,
			new MarkAttendanceRequest("PRESENT", 0L, null, null)));
		assertForbidden(() -> attendance.closeAttendance(clubId, sessionId, markerId,
			new CloseAttendanceRequest("CLOSE", 0L, null)));
		assertThat(attendance.markOrEdit(clubId, sessionId, presidentId, markerId,
			new MarkAttendanceRequest("PRESENT", 0L, null, null)).record().status()).isEqualTo("PRESENT");
	}

	@Test
	void eachDocumentPermissionOpensOnlyItsOwnStep() {
		UUID uploaderId = holderOf(Permission.DOC_01);
		UUID versionerId = holderOf(Permission.DOC_02);
		UUID hiderId = holderOf(Permission.DOC_03);
		DocumentDetailResponse document = documents.upload(clubId, presidentId, pdf(), "Nội quy câu lạc bộ", "", "CLUB",
			null, null, List.of(), "CLUB");

		assertThat(documents.get(clubId, document.id(), uploaderId).allowedActions()).isEmpty();
		assertThat(documents.get(clubId, document.id(), versionerId).allowedActions()).containsExactly("UPLOAD_VERSION");
		assertThat(documents.get(clubId, document.id(), hiderId).allowedActions()).containsExactly("HIDE");
		assertForbidden(() -> documents.uploadVersion(clubId, document.id(), uploaderId, pdf(), "Sửa nội dung",
			document.version()));
		assertForbidden(() -> documents.hide(clubId, document.id(), versionerId,
			new HideDocumentRequest("Không còn dùng", document.version())));
		assertForbidden(() -> documents.upload(clubId, hiderId, pdf(), "Nội quy mới", "", "CLUB", null, null, List.of(),
			"CLUB"));
	}

	@Test
	void eachTaskPermissionOpensOnlyItsOwnView() {
		Instant now = Instant.now();
		tasks.create(clubId, presidentId, new CreateTaskRequest("CLUB", null, "Dọn phòng sinh hoạt", "", presidentId,
			List.of(), now, now.plus(Duration.ofDays(2)), List.of(), "LOW"));
		UUID readerId = holderOf(Permission.TASK_05);
		UUID workloadId = holderOf(Permission.TASK_05, Permission.TASK_06);
		UUID timelineId = holderOf(Permission.TASK_05, Permission.TASK_07);
		UUID assignerId = holderOf(Permission.TASK_01);

		assertThat(taskCount(readerId)).isEqualTo(1);
		assertThat(taskCount(assignerId)).isZero();
		assertThat(workloads.listScopes(clubId, workloadId)).hasSize(1);
		assertThat(workloads.listScopes(clubId, timelineId)).isEmpty();
		assertThat(workloads.getTimeline(clubId, timelineId, null, null, clubs.today(), clubs.today().plusDays(5)).tasks())
			.hasSize(1);
		assertForbidden(() -> workloads.getTimeline(clubId, workloadId, null, null, null, null));
		assertForbidden(() -> workloads.getWorkload(clubId, timelineId, "CLUB", null));
		assertThat(tasks.listAssignableScopes(clubId, assignerId)).singleElement()
			.satisfies(scope -> assertThat(scope.id()).isEqualTo(clubId));
		assertThat(tasks.listAssignableScopes(clubId, readerId)).isEmpty();
	}

	@Test
	void eachEventPermissionOpensOnlyItsOwnTab() {
		UUID attendanceId = holderOf(Permission.EVT_10);
		UUID rosterId = holderOf(Permission.MEM_01);
		UUID reporterId = holderOf(Permission.RPT_03);
		UUID fundReaderId = holderOf(Permission.FIN_15);
		Instant start = Instant.now().plus(Duration.ofDays(5));
		UUID eventId = events.create(clubId, presidentId, new CreateEventRequest("Đêm nhạc", "", start,
			start.plus(Duration.ofHours(3)), "OFFLINE", "Hội trường", null, null, null, false, false, presidentId)).id();

		assertThat(eventActions(eventId, attendanceId)).contains("VIEW_ATTENDANCE").doesNotContain("VIEW_STAFF");
		assertThat(eventActions(eventId, rosterId)).contains("VIEW_STAFF").doesNotContain("VIEW_ATTENDANCE");
		assertThat(eventActions(eventId, reporterId)).contains("VIEW_REPORT").doesNotContain("VIEW_FUND");
		assertThat(eventActions(eventId, fundReaderId)).contains("VIEW_FUND").doesNotContain("VIEW_REPORT");

		assertThat(eventAttendance.getSheet(clubId, eventId, attendanceId, null, null, null, 0, 20)).isNotNull();
		assertForbidden(() -> eventAttendance.getSheet(clubId, eventId, rosterId, null, null, null, 0, 20));
		assertThat(eventReports.report(clubId, eventId, reporterId)).isNotNull();
		assertForbidden(() -> eventReports.report(clubId, eventId, fundReaderId));
	}

	private List<String> eventActions(UUID eventId, UUID viewerId) {
		return events.get(clubId, eventId, viewerId).allowedActions();
	}

	private long taskCount(UUID viewerId) {
		return tasks.listClubTasks(clubId, viewerId, null, null, null, null, null, null, null, 0, 20).totalElements();
	}

	private List<String> sheetActions(UUID sessionId, UUID viewerId) {
		return attendance.getSheet(clubId, sessionId, viewerId, null, null, 0, 20).allowedActions();
	}

	private UUID holderOf(Permission... permissions) {
		UUID accountId = clubs.member(clubId, "Người giữ " + permissions[0].code());
		clubs.holdsCustomRole(clubId, accountId, permissions);
		return accountId;
	}

	private static CreateAssetRequest asset() {
		return new CreateAssetRequest("Loa kéo", "AUDIO_LIGHTING", 1_500_000L, "Kho B1", null, "", new AssetQuantitiesDto(2, 0, 0, 0));
	}

	private static MockMultipartFile pdf() {
		return new MockMultipartFile("file", "noi-quy.pdf", "application/pdf", PDF);
	}

	private static void assertForbidden(ThrowingCallable call) {
		assertDenied(call, ErrorCode.FORBIDDEN);
	}

	private static void assertDenied(ThrowingCallable call, ErrorCode code) {
		assertThatExceptionOfType(BusinessException.class).isThrownBy(call)
			.satisfies(ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
	}

}
