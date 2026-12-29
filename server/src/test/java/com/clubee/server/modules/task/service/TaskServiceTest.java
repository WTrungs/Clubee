package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.Standings;
import com.clubee.server.modules.task.dto.CreateTaskRequest;
import com.clubee.server.modules.task.dto.TaskDetailResponse;
import com.clubee.server.modules.task.dto.TaskSummaryResponse;
import com.clubee.server.modules.task.dto.TaskTransitionRequest;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskCollaborator;
import com.clubee.server.modules.task.entity.TaskOverdueRecord;
import com.clubee.server.modules.task.entity.TaskPriority;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.TaskAttachmentRepository;
import com.clubee.server.modules.task.repository.TaskChangeRepository;
import com.clubee.server.modules.task.repository.TaskCollaboratorRepository;
import com.clubee.server.modules.task.repository.TaskHistoryRepository;
import com.clubee.server.modules.task.repository.TaskOverdueRecordRepository;
import com.clubee.server.modules.task.repository.TaskPrerequisiteRepository;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Duration;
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
class TaskServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID ASSIGNER_ID = UUID.randomUUID();

	private static final UUID OWNER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	@Mock
	private TaskRepository taskRepository;

	@Mock
	private TaskCollaboratorRepository collaboratorRepository;

	@Mock
	private TaskPrerequisiteRepository prerequisiteRepository;

	@Mock
	private TaskHistoryRepository historyRepository;

	@Mock
	private TaskChangeRepository changeRepository;

	@Mock
	private TaskOverdueRecordRepository overdueRecordRepository;

	@Mock
	private TaskAttachmentRepository attachmentRepository;

	@Mock
	private EventTaskScopeProvider eventScopeProvider;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private ClubSettingsQuery clubSettingsQuery;

	@Mock
	private ClubQuery clubs;

	@Mock
	private ContributionLedger ledger;

	@Mock
	private TaskNotices notices;

	@Mock
	private ClubMutationLock locks;

	private TaskService taskService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		lenient().when(clubSettingsQuery.activitySettingsOf(CLUB_ID)).thenReturn(ClubActivitySettings.DEFAULTS);
		lenient().when(overdueRecordRepository.findByTaskIdOrderByRecordedAtDescIdDesc(any())).thenReturn(List.of());
		TaskGuard guard = new TaskGuard(
			membershipQuery, clubAccess, accountDirectory, clubSettingsQuery, eventScopeProvider,
			mock(MemberEventDuties.class), mock(DepartmentQuery.class), mock(MemberDepartments.class), clubs);
		taskService = new TaskService(
			taskRepository, collaboratorRepository, prerequisiteRepository, historyRepository,
			changeRepository, overdueRecordRepository, attachmentRepository, eventScopeProvider, guard, ledger,
			notices, locks, clock);
	}

	@Test
	void createAndRunFullLifecycleTransitions() {
		mockMember(ASSIGNER_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.ASSIGN_TASK)));
		mockMember(OWNER_ID, AccessView.NONE);
		when(membershipQuery.findWorkingByClub(CLUB_ID)).thenReturn(List.of(
			new MembershipView(UUID.randomUUID(), CLUB_ID, ASSIGNER_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1)),
			new MembershipView(UUID.randomUUID(), CLUB_ID, OWNER_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(
			ASSIGNER_ID, new PersonName(ASSIGNER_ID, "Chủ nhiệm"),
			OWNER_ID, new PersonName(OWNER_ID, "Minh")));
		UUID taskId = UUID.randomUUID();
		when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
			Task t = inv.getArgument(0);
			if (t.getId() == null) {
				ReflectionTestUtils.setField(t, "id", taskId);
			}
			return t;
		});
		when(collaboratorRepository.findByTaskIdAndActiveTrue(any())).thenReturn(List.of());
		when(prerequisiteRepository.findByTaskIdAndActiveTrue(any())).thenReturn(List.of());
		when(historyRepository.findByTaskIdOrderByAtDescIdDesc(any())).thenReturn(List.of());
		when(changeRepository.findByTaskIdOrderByAtDescIdDesc(any())).thenReturn(List.of());
		when(attachmentRepository.findByTaskIdAndKindOrderByCreatedAtAscIdAsc(any(), any())).thenReturn(List.of());

		TaskDetailResponse created = taskService.create(CLUB_ID, ASSIGNER_ID, new CreateTaskRequest(
			"CLUB", null, "Thiết kế poster", "Poster chương trình tháng 11",
			OWNER_ID, List.of(), NOW, NOW.plus(Duration.ofDays(3)), List.of(), "HIGH"));
		assertThat(created.status()).isEqualTo("ASSIGNED");
		verify(notices).assigned(any(Task.class), eq(Set.of()), eq(ASSIGNER_ID));

		Task entity = Task.create(CLUB_ID, "CLB", TaskScopeType.CLUB, null, "Thiết kế poster",
			"Poster chương trình tháng 11", ASSIGNER_ID, OWNER_ID, NOW, NOW.plus(Duration.ofDays(3)), TaskPriority.HIGH);
		ReflectionTestUtils.setField(entity, "id", taskId);
		when(taskRepository.findByIdAndClubIdForUpdate(taskId, CLUB_ID)).thenReturn(Optional.of(entity));

		TaskDetailResponse started = taskService.transition(
			CLUB_ID, taskId, OWNER_ID, new TaskTransitionRequest("START", 0L, null, null, null, List.of()));
		assertThat(started.status()).isEqualTo("IN_PROGRESS");

		TaskDetailResponse submitted = taskService.transition(
			CLUB_ID, taskId, OWNER_ID, new TaskTransitionRequest("SUBMIT", 0L, "Đã hoàn thành bản thiết kế cuối", null, null, List.of()));
		assertThat(submitted.status()).isEqualTo("PENDING_REVIEW");
		verifyNoInteractions(ledger);

		TaskDetailResponse returned = taskService.transition(CLUB_ID, taskId, ASSIGNER_ID,
			new TaskTransitionRequest("REQUEST_CHANGES", 0L, null, "Đổi màu nền", null, List.of()));
		assertThat(returned.status()).isEqualTo("IN_PROGRESS");
		verify(notices).changesRequested(entity, ASSIGNER_ID);
		taskService.transition(CLUB_ID, taskId, OWNER_ID,
			new TaskTransitionRequest("SUBMIT", 0L, "Đã đổi màu nền", null, null, List.of()));

		TaskDetailResponse approved = taskService.transition(
			CLUB_ID, taskId, ASSIGNER_ID, new TaskTransitionRequest("APPROVE", 0L, null, "Tốt lắm", null, List.of()));
		assertThat(approved.status()).isEqualTo("DONE");
		verify(ledger).recordTaskDone(
			new ActivityRef(CLUB_ID, ContributionRefType.TASK, taskId, "Thiết kế poster"), OWNER_ID,
			NOW.plus(Duration.ofDays(3)), NOW);

		assertThatThrownBy(() -> taskService.transition(
			CLUB_ID, taskId, ASSIGNER_ID, new TaskTransitionRequest("CANCEL", 0L, null, null, "Hủy sau khi xong", List.of())))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.INVALID_TRANSITION);
	}

	@Test
	void cancellingTellsThePeopleInvolved() {
		mockMember(ASSIGNER_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.ASSIGN_TASK)));
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(
			ASSIGNER_ID, new PersonName(ASSIGNER_ID, "Chủ nhiệm"),
			OWNER_ID, new PersonName(OWNER_ID, "Minh")));
		UUID taskId = UUID.randomUUID();
		Task entity = Task.create(CLUB_ID, "CLB", TaskScopeType.CLUB, null, "Thiết kế poster",
			"Poster chương trình tháng 11", ASSIGNER_ID, OWNER_ID, NOW, NOW.plus(Duration.ofDays(3)),
			TaskPriority.HIGH);
		ReflectionTestUtils.setField(entity, "id", taskId);
		when(taskRepository.findByIdAndClubIdForUpdate(taskId, CLUB_ID)).thenReturn(Optional.of(entity));

		TaskDetailResponse cancelled = taskService.transition(CLUB_ID, taskId, ASSIGNER_ID,
			new TaskTransitionRequest("CANCEL", 0L, null, null, "Không in poster nữa", List.of()));

		assertThat(cancelled.status()).isEqualTo("CANCELLED");
		verify(notices).cancelled(entity, Set.of(), ASSIGNER_ID);
	}

	@Test
	void attentionFlagFollowsTheListBeingRead() {
		mockMember(OWNER_ID, AccessView.NONE);
		when(accountDirectory.namesOf(any())).thenReturn(Map.of());
		Task assigned = givenTask("Mới giao", OWNER_ID, ASSIGNER_ID, TaskStatus.ASSIGNED);
		Task started = givenTask("Đang làm", OWNER_ID, ASSIGNER_ID, TaskStatus.IN_PROGRESS);
		Task toReview = givenTask("Chờ tôi nghiệm thu", ASSIGNER_ID, OWNER_ID, TaskStatus.PENDING_REVIEW);
		TaskCollaborator helping = mock(TaskCollaborator.class);
		when(helping.getTaskId()).thenReturn(toReview.getId());
		when(taskRepository.findByOwnerId(OWNER_ID)).thenReturn(List.of(assigned, started));
		when(collaboratorRepository.findByAccountIdAndActiveTrue(OWNER_ID)).thenReturn(List.of(helping));
		when(taskRepository.findByIdIn(any())).thenReturn(List.of(toReview));
		when(taskRepository.findByClubId(CLUB_ID)).thenReturn(List.of(assigned, started, toReview));

		assertThat(flagged(taskService.listMyTasks(OWNER_ID, null, null, null, null, null, null, 0, 20)))
			.containsExactly("Mới giao");
		assertThat(flagged(taskService.listClubTasks(CLUB_ID, OWNER_ID, null, null, null, null, null, null, null, 0, 20)))
			.containsExactlyInAnyOrder("Mới giao", "Chờ tôi nghiệm thu");
	}

	private static List<String> flagged(PageResponse<TaskSummaryResponse> page) {
		assertThat(page.content()).hasSize(3);
		return page.content().stream()
			.filter(TaskSummaryResponse::actionRequired)
			.map(TaskSummaryResponse::title)
			.toList();
	}

	private static Task givenTask(String title, UUID ownerId, UUID assignerId, TaskStatus status) {
		Task task = Task.create(CLUB_ID, "CLB", TaskScopeType.CLUB, null, title, "", assignerId, ownerId, NOW,
			NOW.plus(Duration.ofDays(3)), TaskPriority.MEDIUM);
		ReflectionTestUtils.setField(task, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(task, "status", status);
		return task;
	}

	private void mockMember(UUID accountId, AccessView access) {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, accountId))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, CLUB_ID, accountId, MemberStatus.ACTIVE, access);
	}

}
