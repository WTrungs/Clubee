package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.within;

import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.attendance.dto.AttendanceRowResponse;
import com.clubee.server.modules.attendance.dto.CreateSessionRequest;
import com.clubee.server.modules.attendance.dto.SessionDetailResponse;
import com.clubee.server.modules.attendance.dto.SessionScopeOptionResponse;
import com.clubee.server.modules.attendance.service.AbsenceRequestService;
import com.clubee.server.modules.attendance.dto.CreateAbsenceRequestDto;
import com.clubee.server.modules.attendance.service.CalendarService;
import com.clubee.server.modules.attendance.service.SessionAttendanceService;
import com.clubee.server.modules.attendance.service.SessionService;
import com.clubee.server.modules.club.service.ClubService;
import com.clubee.server.modules.document.dto.DocumentDetailResponse;
import com.clubee.server.modules.document.dto.DocumentOwnerRef;
import com.clubee.server.modules.document.dto.HideDocumentRequest;
import com.clubee.server.modules.document.service.DocumentService;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.notification.dto.AnnouncementAudienceResponse;
import com.clubee.server.modules.notification.dto.SendAnnouncementRequest;
import com.clubee.server.modules.notification.service.AnnouncementService;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.dto.DepartmentResponse;
import com.clubee.server.modules.org.service.DepartmentService;
import com.clubee.server.modules.statistics.service.NavCountService;
import com.clubee.server.modules.task.dto.CreateTaskRequest;
import com.clubee.server.modules.task.dto.TaskDetailResponse;
import com.clubee.server.modules.task.dto.TaskLinkResponse;
import com.clubee.server.modules.task.dto.TaskScopeOptionResponse;
import com.clubee.server.modules.task.dto.WorkloadResponse;
import com.clubee.server.modules.task.dto.WorkloadScopeResponse;
import com.clubee.server.modules.task.service.TaskService;
import com.clubee.server.modules.task.service.TaskWorkloadService;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
class DepartmentScopeIT {

	private static final byte[] PDF = "%PDF-1.7 noi dung".getBytes(StandardCharsets.UTF_8);

	@Autowired
	private TestClubs clubs;

	@Autowired
	private SessionService sessions;

	@Autowired
	private SessionAttendanceService attendance;

	@Autowired
	private AbsenceRequestService absences;

	@Autowired
	private CalendarService calendar;

	@Autowired
	private TaskService tasks;

	@Autowired
	private TaskWorkloadService workloads;

	@Autowired
	private DocumentService documents;

	@Autowired
	private AnnouncementService announcements;

	@Autowired
	private DepartmentService departments;

	@Autowired
	private ClubService clubService;

	@Autowired
	private NavCountService navCounts;

	private UUID clubId;

	private UUID presidentId;

	private UUID headId;

	private UUID insiderId;

	private UUID outsiderId;

	private UUID mediaId;

	private UUID musicId;

	@BeforeEach
	void setUp() {
		presidentId = clubs.account("Lê Chủ Nhiệm");
		clubId = clubs.club(presidentId);
		mediaId = clubs.department(clubId, "Truyền thông");
		musicId = clubs.department(clubId, "Âm nhạc");
		headId = clubs.member(clubId, "Trần Trưởng Ban");
		clubs.leadsDepartment(clubId, headId, mediaId);
		insiderId = clubs.member(clubId, "Nguyễn Trong Ban");
		clubs.moveTo(clubId, insiderId, mediaId);
		outsiderId = clubs.member(clubId, "Phạm Ban Khác");
		clubs.moveTo(clubId, outsiderId, musicId);
	}

	@Test
	void departmentHeadSeesTheButtonsOfTheirDepartment() {
		assertThat(clubService.get(clubId, headId).allowedActions())
			.contains("ASSIGN_TASK", "SEND_ANNOUNCEMENT", "VIEW_WORKLOAD", "VIEW_TIMELINE", "VIEW_DEPARTMENT_REPORTS")
			.doesNotContain("MANAGE_ASSETS", "OPEN_DUES", "EXPORT_MEMBERS", "ASSIGN_PRESIDENCY");
		assertThat(clubService.get(clubId, presidentId).allowedActions())
			.contains("ASSIGN_TASK", "SEND_ANNOUNCEMENT", "VIEW_WORKLOAD", "VIEW_TIMELINE", "VIEW_DEPARTMENT_REPORTS",
				"MANAGE_ASSETS", "MANAGE_CONTRIBUTIONS", "EXPORT_MEMBERS", "VIEW_PERSONNEL_HISTORY",
				"VIEW_CONTRIBUTION_LEADERBOARD", "ASSIGN_PRESIDENCY")
			.doesNotContain("OPEN_DUES");
		UUID treasurerId = clubs.member(clubId, "Đỗ Thủ Quỹ");
		clubs.holdsClubPosition(clubId, treasurerId, PositionRole.TREASURER);
		assertThat(clubService.get(clubId, treasurerId).allowedActions()).contains("OPEN_DUES", "MANAGE_ASSETS")
			.doesNotContain("ASSIGN_PRESIDENCY");
		assertThat(clubService.get(clubId, insiderId).allowedActions())
			.containsExactlyInAnyOrder("PROPOSE_EVENT", "REQUEST_PRESIDENCY_TRANSFER");
	}

	@Test
	void departmentSessionConcernsOnlyItsMembers() {
		assertThat(sessions.scopes(clubId, headId)).extracting(SessionScopeOptionResponse::name)
			.containsExactly("Ban Truyền thông");
		assertThat(sessions.scopes(clubId, presidentId)).extracting(SessionScopeOptionResponse::name)
			.containsExactly("Toàn CLB", "Ban Âm nhạc", "Ban Truyền thông");
		assertThat(sessions.scopes(clubId, insiderId)).isEmpty();

		SessionDetailResponse created = sessions.create(clubId, headId, session("DEPARTMENT", mediaId));

		assertThat(created.scope().departmentName()).isEqualTo("Truyền thông");
		assertThat(created.allowedActions()).contains("VIEW_ATTENDANCE", "EDIT", "CANCEL", "REQUEST_ABSENCE");
		assertThat(sessions.get(clubId, created.id(), insiderId).allowedActions()).containsExactly("REQUEST_ABSENCE");
		assertThat(sessions.get(clubId, created.id(), outsiderId).allowedActions()).isEmpty();
		assertThat(sessions.get(clubId, created.id(), presidentId).allowedActions()).contains("VIEW_ATTENDANCE", "EDIT");
		assertThat(attendance.getSheet(clubId, created.id(), headId, null, null, 0, 50).rows().content())
			.extracting(row -> row.person().id()).containsExactlyInAnyOrder(headId, insiderId);
		assertThat(attendance.getSheet(clubId, created.id(), headId, null, null, 0, 50).rows().content())
			.extracting(AttendanceRowResponse::departmentName).containsOnly("Truyền thông");
		LocalDate day = clubs.today().plusDays(1);
		assertThat(calendar.myCalendar(insiderId, day, day.plusDays(2), null).items()).hasSize(1);
		assertThat(calendar.myCalendar(outsiderId, day, day.plusDays(2), null).items()).isEmpty();

		assertDenied(() -> sessions.create(clubId, headId, session("DEPARTMENT", musicId)), ErrorCode.FORBIDDEN);
		assertDenied(() -> sessions.create(clubId, headId, session("CLUB", null)), ErrorCode.FORBIDDEN);
		assertDenied(() -> absences.submit(clubId, created.id(), outsiderId, new CreateAbsenceRequestDto("Bận việc nhà")),
			ErrorCode.FORBIDDEN);
	}

	@Test
	void departmentHeadIsToldAboutAbsencesOfTheirDepartmentOnly() {
		SessionDetailResponse media = sessions.create(clubId, presidentId, session("DEPARTMENT", mediaId));
		SessionDetailResponse music = sessions.create(clubId, presidentId, session("DEPARTMENT", musicId));
		absences.submit(clubId, media.id(), insiderId, new CreateAbsenceRequestDto("Bận việc nhà"));
		absences.submit(clubId, music.id(), outsiderId, new CreateAbsenceRequestDto("Bận việc nhà"));

		assertThat(navCounts.countsOf(headId, clubId.toString()).items().sessions()).isEqualTo(1);
		assertThat(navCounts.countsOf(presidentId, clubId.toString()).items().sessions()).isEqualTo(2);
		assertThat(absences.list(clubId, media.id(), headId)).singleElement()
			.satisfies(row -> assertThat(row.allowedActions()).containsExactly("DECIDE"));
		assertDenied(() -> absences.list(clubId, music.id(), headId), ErrorCode.FORBIDDEN);
	}

	@Test
	void departmentTaskGoesToItsMembersAndCountsForTheDepartment() {
		assertThat(tasks.listAssignableScopes(clubId, headId)).singleElement().satisfies(scope -> {
			assertThat(scope.name()).isEqualTo("Ban Truyền thông");
			assertThat(scope.members()).extracting(TaskScopeOptionResponse.ScopeMemberOption::departmentName)
				.containsOnly("Truyền thông");
			assertThat(scope.members()).extracting(TaskScopeOptionResponse.ScopeMemberOption::id)
				.containsExactlyInAnyOrder(headId, insiderId);
		});

		TaskDetailResponse task = tasks.create(clubId, headId, task(mediaId, insiderId));

		assertThat(task.scope().name()).isEqualTo("Ban Truyền thông");
		assertThat(task.allowedActions()).contains("CANCEL", "REASSIGN", "CHANGE_DUE", "CHANGE_PREREQUISITES");
		assertThat(titlesFor(presidentId, null)).containsExactly("Thiết kế poster");
		assertThat(titlesFor(headId, mediaId)).containsExactly("Thiết kế poster");
		assertThat(titlesFor(headId, musicId)).isEmpty();
		assertThat(titlesFor(outsiderId, null)).isEmpty();
		assertThat(tasks.clubTaskFacets(clubId, headId).departments()).singleElement()
			.satisfies(option -> assertThat(option.name()).isEqualTo("Ban Truyền thông"));
		assertThat(departments.list(clubId, headId, null)).filteredOn(row -> row.id().equals(mediaId))
			.extracting(DepartmentResponse::openTaskCount).containsExactly(1);

		assertDenied(() -> tasks.create(clubId, headId, task(mediaId, outsiderId)), ErrorCode.VALIDATION);
		assertDenied(() -> tasks.create(clubId, headId, task(musicId, outsiderId)), ErrorCode.SCOPE_FORBIDDEN);
		assertDenied(() -> tasks.create(clubId, insiderId, task(mediaId, insiderId)), ErrorCode.SCOPE_FORBIDDEN);
		assertDenied(() -> tasks.get(clubId, task.id(), outsiderId), ErrorCode.FORBIDDEN);
	}

	@Test
	void workloadAndTimelineOpenOnlyForTheManagedDepartment() {
		tasks.create(clubId, headId, task(mediaId, insiderId));

		assertThat(workloads.listScopes(clubId, headId)).extracting(WorkloadScopeResponse::name)
			.containsExactly("Ban Truyền thông");
		assertThat(workloads.listScopes(clubId, presidentId)).extracting(WorkloadScopeResponse::type)
			.containsExactly("CLUB", "DEPARTMENT", "DEPARTMENT");
		WorkloadResponse workload = workloads.getWorkload(clubId, headId, "DEPARTMENT", mediaId);
		assertThat(workload.rows()).extracting(row -> row.person().id(), WorkloadResponse.WorkloadRow::open)
			.containsExactlyInAnyOrder(org.assertj.core.api.Assertions.tuple(insiderId, 1),
				org.assertj.core.api.Assertions.tuple(headId, 0));
		assertThat(workloads.getTimeline(clubId, headId, null, null, clubs.today(), clubs.today().plusDays(7)).tasks())
			.hasSize(1);
		assertDenied(() -> workloads.getWorkload(clubId, headId, "DEPARTMENT", musicId), ErrorCode.FORBIDDEN);
		assertDenied(() -> workloads.getWorkload(clubId, headId, "DEPARTMENT", UUID.randomUUID()),
			ErrorCode.SCOPE_NOT_FOUND);
		assertDenied(() -> workloads.getWorkload(clubId, insiderId, "CLUB", null), ErrorCode.FORBIDDEN);
	}

	@Test
	void departmentDocumentStaysInsideTheDepartment() {
		assertThat(documents.listScopes(clubId, headId)).extracting(DocumentOwnerRef::name)
			.containsExactly("Ban Truyền thông");

		DocumentDetailResponse document = upload(headId, mediaId);

		assertThat(document.owner().name()).isEqualTo("Ban Truyền thông");
		assertThat(document.allowedActions()).containsExactly("UPLOAD_VERSION", "HIDE");
		assertThat(documents.get(clubId, document.id(), insiderId).allowedActions()).isEmpty();
		assertThat(documents.get(clubId, document.id(), presidentId).allowedActions())
			.containsExactly("UPLOAD_VERSION", "HIDE");
		assertDenied(() -> documents.get(clubId, document.id(), outsiderId), ErrorCode.FORBIDDEN);
		assertDenied(() -> upload(headId, musicId), ErrorCode.FORBIDDEN);
		assertDenied(() -> upload(insiderId, mediaId), ErrorCode.FORBIDDEN);
	}

	@Test
	void linkedTasksHideDetailsTheViewerCannotOpen() {
		TaskDetailResponse sound = tasks.create(clubId, presidentId, task(musicId, outsiderId));
		Instant now = Instant.now();
		TaskDetailResponse poster = tasks.create(clubId, presidentId, new CreateTaskRequest("DEPARTMENT", mediaId,
			"Đăng poster", "", insiderId, List.of(), now, now.plus(Duration.ofDays(2)), List.of(sound.id()), "LOW"));

		assertThat(tasks.get(clubId, poster.id(), insiderId).prerequisites()).containsExactly(new TaskLinkResponse(
			sound.id(), clubId, sound.title(), "ASSIGNED", false, null, null, null, false));
		assertThat(tasks.get(clubId, sound.id(), outsiderId).dependents()).singleElement().satisfies(link -> {
			assertThat(link.canOpen()).isFalse();
			assertThat(link.owner()).isNull();
		});
		assertThat(tasks.get(clubId, poster.id(), presidentId).prerequisites()).singleElement().satisfies(link -> {
			assertThat(link.canOpen()).isTrue();
			assertThat(link.scopeName()).isEqualTo("Ban Âm nhạc");
			assertThat(link.owner().id()).isEqualTo(outsiderId);
			assertThat(link.dueAt()).isCloseTo(sound.dueAt(), within(1, ChronoUnit.MILLIS));
		});
	}

	@Test
	void departmentHeadCannotHideADocumentKeptForTheBoard() {
		DocumentDetailResponse document = documents.upload(clubId, headId,
			new MockMultipartFile("file", "de-xuat.pdf", "application/pdf", PDF), "Đề xuất nhân sự", "", "DEPARTMENT",
			mediaId, null, List.of(), "BOARD");

		assertDenied(() -> documents.get(clubId, document.id(), headId), ErrorCode.FORBIDDEN);
		assertDenied(() -> documents.hide(clubId, document.id(), headId,
			new HideDocumentRequest("Không còn dùng", document.version())), ErrorCode.DOCUMENT_NOT_FOUND);
		assertThat(documents.get(clubId, document.id(), presidentId).hidden()).isNull();
	}

	@Test
	void announcementReachesTheDepartmentOnly() {
		assertThat(announcements.audiences(clubId, headId)).extracting(AnnouncementAudienceResponse::label)
			.containsExactly("Ban Truyền thông");
		assertThat(announcements.audiences(clubId, presidentId)).extracting(AnnouncementAudienceResponse::label)
			.containsExactly("Toàn CLB", "Ban Âm nhạc", "Ban Truyền thông");

		assertThat(announcements.send(clubId, headId, announcement(mediaId)).recipientCount()).isEqualTo(1);
		assertDenied(() -> announcements.send(clubId, headId, announcement(musicId)), ErrorCode.FORBIDDEN);
	}

	private List<String> titlesFor(UUID viewerId, UUID departmentId) {
		return tasks.listClubTasks(clubId, viewerId, null, null, null, null, departmentId, null, null, 0, 20).content()
			.stream().map(task -> task.title()).toList();
	}

	private DocumentDetailResponse upload(UUID actorId, UUID departmentId) {
		return documents.upload(clubId, actorId, new MockMultipartFile("file", "ke-hoach.pdf", "application/pdf", PDF),
			"Kế hoạch truyền thông", "", "DEPARTMENT", departmentId, null, List.of(), "OWNER");
	}

	private static CreateSessionRequest session(String scopeType, UUID departmentId) {
		Instant start = Instant.now().plus(Duration.ofDays(2));
		return new CreateSessionRequest(scopeType, departmentId, "Họp ban", "", start, start.plus(Duration.ofHours(1)),
			"Phòng B2", null, null);
	}

	private static CreateTaskRequest task(UUID departmentId, UUID ownerId) {
		Instant now = Instant.now();
		return new CreateTaskRequest("DEPARTMENT", departmentId, "Thiết kế poster", "", ownerId, List.of(), now,
			now.plus(Duration.ofDays(3)), List.of(), "MEDIUM");
	}

	private static SendAnnouncementRequest announcement(UUID departmentId) {
		return new SendAnnouncementRequest(new SendAnnouncementRequest.Audience("DEPARTMENT", departmentId.toString()),
			"Họp ban tối nay", "Tối nay 19 giờ.", false);
	}

	private static void assertDenied(ThrowingCallable call, ErrorCode code) {
		assertThatExceptionOfType(BusinessException.class).isThrownBy(call)
			.satisfies(ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
	}

}
