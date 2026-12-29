package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ExportedSheet;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.event.api.EventScopeInfo;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Standings;
import com.clubee.server.modules.task.dto.TaskPersonRef;
import com.clubee.server.modules.task.dto.TaskScopeRef;
import com.clubee.server.modules.task.dto.TimelineExportRequest;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskPriority;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TimelineExportServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID EVENT_ID = UUID.randomUUID();

	private static final UUID VIEWER_ID = UUID.randomUUID();

	private static final UUID AN_ID = UUID.randomUUID();

	private static final UUID BINH_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-03T05:00:00Z");

	@Mock
	private TaskRepository taskRepository;

	@Mock
	private EventTaskScopeProvider eventScopeProvider;

	@Mock
	private TaskService taskService;

	@Mock
	private TaskGuard guard;

	@Mock
	private AuditTrail auditTrail;

	@Mock
	private ClubAccess clubAccess;

	private TaskWorkloadService workload;

	private TimelineExportService service;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		workload = new TaskWorkloadService(taskRepository, eventScopeProvider, taskService, guard, clock);
		service = new TimelineExportService(workload, guard, auditTrail, new ReportExporter(), clock);
		givenViewer(Standings.board(CLUB_ID));
		lenient().when(guard.clubNameOf(CLUB_ID)).thenReturn("CLB Guitar");
		lenient().when(guard.scopesOf(anyCollection())).thenReturn(new TaskScopes(Map.of(), Map.of()));
		lenient().when(guard.personRefsOf(any())).thenReturn(Map.of(
			AN_ID, new TaskPersonRef(AN_ID, "Lê An"), BINH_ID, new TaskPersonRef(BINH_ID, "Đỗ Thị Bình")));
	}

	@Test
	void openTasksAreColouredDayByDay() throws Exception {
		Task venue = task("Thuê hội trường", AN_ID, TaskStatus.IN_PROGRESS, "2026-12-01T02:00:00Z",
			"2026-12-02T10:00:00Z");
		Task poster = task("Thiết kế poster", BINH_ID, TaskStatus.ASSIGNED, "2026-12-02T17:30:00Z",
			"2026-12-10T10:00:00Z");
		Task budget = task("Dự toán", AN_ID, TaskStatus.DONE, "2026-11-20T02:00:00Z", "2026-12-02T10:00:00Z");
		stored(venue, poster, budget);
		when(taskService.activePrerequisitesMap(any())).thenReturn(Map.of(
			poster.getId(), List.of(budget.getId(), venue.getId(), UUID.randomUUID())));

		ExportedFile file = service.export(CLUB_ID, VIEWER_ID,
			request("2026-12-01", "2026-12-04", "OPEN", null, false));

		assertThat(file.fileName()).isEqualTo("timeline-cong-viec-2026-12-03.xlsx");
		ExportedSheet sheet = ExportedSheet.read(file.content());
		assertThat(sheet.name()).isEqualTo("Timeline");
		assertThat(sheet.heading()).containsExactly(
			"Timeline công việc",
			"CLB Guitar · Toàn CLB",
			"Từ 01/12/2026 đến 04/12/2026",
			"Bộ lọc: Còn làm",
			"Ô tô màu là ngày nằm trong khoảng từ bắt đầu tới hạn; màu đỏ là việc quá hạn.");
		assertThat(sheet.header()).containsExactly("Việc", "Phạm vi", "Người chính", "Trạng thái", "Bắt đầu", "Hạn",
			"Việc tiền đề", "01/12", "02/12", "03/12", "04/12");
		assertThat(sheet.widths()).containsExactly(36, 24, 22, 20, 18, 18, 30, 6, 6, 6, 6);
		assertThat(sheet.rows()).containsExactly(
			List.of("Thuê hội trường", "Toàn CLB", "Lê An", "Đang làm, quá hạn", "09:00 01/12/2026",
				"17:00 02/12/2026", "", "", "", "", ""),
			List.of("Thiết kế poster", "Toàn CLB", "Đỗ Thị Bình", "Mới giao", "00:30 03/12/2026",
				"17:00 10/12/2026", "Dự toán; Thuê hội trường", "", "", "", ""));
		assertThat(sheet.fillsOfRow(0).subList(7, 11)).containsExactly("FCA5A5", "FCA5A5", "", "");
		assertThat(sheet.fillsOfRow(1).subList(7, 11)).containsExactly("", "", "BFDBFE", "BFDBFE");
		verify(auditTrail).recordExport(VIEWER_ID, CLUB_ID, "Timeline công việc Toàn CLB", ExportFormat.XLSX, 2);
	}

	@Test
	void everyStatusHasItsOwnColour() throws Exception {
		stored(task("A", AN_ID, TaskStatus.ASSIGNED, "2026-12-03T01:00:00Z", "2026-12-03T10:00:00Z"),
			task("B", AN_ID, TaskStatus.IN_PROGRESS, "2026-12-03T02:00:00Z", "2026-12-03T10:00:00Z"),
			task("C", AN_ID, TaskStatus.PENDING_REVIEW, "2026-12-03T03:00:00Z", "2026-12-03T10:00:00Z"),
			task("D", AN_ID, TaskStatus.DONE, "2026-12-03T04:00:00Z", "2026-12-03T10:00:00Z"),
			task("E", AN_ID, TaskStatus.CANCELLED, "2026-12-03T05:00:00Z", "2026-12-03T10:00:00Z"));

		ExportedSheet sheet = read(request("2026-12-03", "2026-12-03", "ALL", null, false));

		assertThat(sheet.heading()).contains("Bộ lọc: Tất cả");
		assertThat(sheet.rows().stream().map(row -> row.get(3))).containsExactly(
			"Mới giao", "Đang làm", "Chờ nghiệm thu", "Hoàn thành", "Đã hủy");
		assertThat(sheet.fills().stream().skip(1).map(row -> row.get(7))).containsExactly(
			"BFDBFE", "C4B5FD", "FDE68A", "BBF7D0", "E2E8F0");
	}

	@Test
	void filtersByStatusOwnerAndOverdue() throws Exception {
		stored(task("Trễ của An", AN_ID, TaskStatus.IN_PROGRESS, "2026-12-01T01:00:00Z", "2026-12-02T10:00:00Z"),
			task("Trễ của Bình", BINH_ID, TaskStatus.ASSIGNED, "2026-12-01T02:00:00Z", "2026-12-02T10:00:00Z"),
			task("Còn hạn của An", AN_ID, TaskStatus.IN_PROGRESS, "2026-12-01T03:00:00Z", "2026-12-04T10:00:00Z"));

		ExportedSheet overdue = read(request("2026-12-01", "2026-12-04", "OPEN", AN_ID, true));
		ExportedSheet assigned = read(request("2026-12-01", "2026-12-04", "ASSIGNED", null, false));
		ExportedSheet nobody = read(request("2026-12-01", "2026-12-04", "OPEN", UUID.randomUUID(), false));

		assertThat(overdue.heading()).contains("Bộ lọc: Còn làm, người chính Lê An, chỉ việc quá hạn");
		assertThat(overdue.rows()).extracting(List::getFirst).containsExactly("Trễ của An");
		assertThat(assigned.heading()).contains("Bộ lọc: Mới giao");
		assertThat(assigned.rows()).extracting(List::getFirst).containsExactly("Trễ của Bình");
		assertThat(nobody.heading()).contains("Bộ lọc: Còn làm");
		assertThat(nobody.rows()).isEmpty();
	}

	@Test
	void errorsComeInTheOrderOfTheSpec() {
		TimelineExportRequest wrong = new TimelineExportRequest(
			"pdf", "EVENT", EVENT_ID, "x", "2026-12-04", "LATE", null, false);
		givenViewer(Standings.member(CLUB_ID, MemberStatus.ACTIVE));
		when(eventScopeProvider.listManagedEvents(any(), any(), any())).thenReturn(List.of());
		assertFails(wrong, ErrorCode.FORBIDDEN, null);

		givenViewer(Standings.board(CLUB_ID));
		assertFails(wrong, ErrorCode.VALIDATION, "format");
		wrong = new TimelineExportRequest("xlsx", "EVENT", EVENT_ID, "x", "2026-12-04", "LATE", null, false);
		assertFails(wrong, ErrorCode.SCOPE_NOT_FOUND, null);
		EventScopeInfo other = new EventScopeInfo(
			"EVENT", EVENT_ID, "Đêm nhạc", EVENT_ID, "Đêm nhạc", "APPROVED", false, null, VIEWER_ID, List.of());
		when(guard.scopeExists(CLUB_ID, TaskScopeType.EVENT, EVENT_ID)).thenReturn(true);
		assertFails(wrong, ErrorCode.FORBIDDEN, null);
		when(eventScopeProvider.listManagedEvents(any(), any(), any())).thenReturn(List.of(other));
		assertFails(wrong, ErrorCode.VALIDATION, "from");
		assertFails(new TimelineExportRequest(
			"xlsx", "EVENT", EVENT_ID, "2026-12-01", "2026-12-04", "LATE", null, false),
				ErrorCode.VALIDATION, "status");
		verifyNoInteractions(auditTrail);
	}

	@Test
	void rangeHoldsAtMostNinetyTwoDays() throws Exception {
		stored();
		assertThat(read(request("2026-12-01", "2027-03-02", "OPEN", null, false)).header()).hasSize(7 + 92);
		assertThat(workload.getTimeline(CLUB_ID, VIEWER_ID, null, null, LocalDate.of(2026, 12, 1),
			LocalDate.of(2027, 3, 2)).to()).isEqualTo(LocalDate.of(2027, 3, 2));

		assertFails(request("2026-12-01", "2027-03-03", "OPEN", null, false), ErrorCode.VALIDATION, "from");
		assertFails(request("2026-12-04", "2026-12-03", "OPEN", null, false), ErrorCode.VALIDATION, "from");
		assertFails(request(null, "2026-12-03", "OPEN", null, false), ErrorCode.VALIDATION, "from");
		assertFails(request("2026-12-01", "2026-13-40", "OPEN", null, false), ErrorCode.VALIDATION, "from");
		assertThatThrownBy(() -> workload.getTimeline(CLUB_ID, VIEWER_ID, null, null, LocalDate.of(2026, 12, 1),
			LocalDate.of(2027, 3, 3))).isInstanceOf(BusinessException.class);
	}

	@Test
	void timelineOnScreenStillFillsAMissingRange() {
		stored();
		var timeline = workload.getTimeline(CLUB_ID, VIEWER_ID, null, null, null, null);
		assertThat(timeline.from()).isEqualTo(LocalDate.of(2026, 11, 26));
		assertThat(timeline.to()).isEqualTo(LocalDate.of(2026, 12, 26));
	}

	private void assertFails(TimelineExportRequest request, ErrorCode code, String field) {
		assertThatThrownBy(() -> service.export(CLUB_ID, VIEWER_ID, request))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(code);
				if (field == null) {
					assertThat(ex.getFieldErrorKeys()).isEmpty();
				}
				else {
					assertThat(ex.getFieldErrorKeys()).containsOnlyKeys(field);
				}
			});
	}

	private ExportedSheet read(TimelineExportRequest request) throws Exception {
		return ExportedSheet.read(service.export(CLUB_ID, VIEWER_ID, request).content());
	}

	private void stored(Task... tasks) {
		when(taskRepository.findByClubId(CLUB_ID)).thenReturn(List.of(tasks));
	}

	private static TimelineExportRequest request(
			String from, String to, String status, UUID ownerId, boolean overdue) {
		return new TimelineExportRequest("xlsx", null, null, from, to, status, ownerId, overdue);
	}

	private static Task task(String title, UUID ownerId, TaskStatus status, String startAt, String dueAt) {
		Task task = Task.create(CLUB_ID, "CLB Guitar", TaskScopeType.CLUB, null, title, "", VIEWER_ID, ownerId,
			Instant.parse(startAt), Instant.parse(dueAt), TaskPriority.MEDIUM);
		ReflectionTestUtils.setField(task, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(task, "status", status);
		return task;
	}

	private void givenViewer(ClubStanding standing) {
		Standings.given(clubAccess, VIEWER_ID, standing);
		lenient().when(guard.viewerOf(VIEWER_ID)).thenAnswer(call -> new TaskViewer(VIEWER_ID, clubAccess, Set.of()));
	}

}
