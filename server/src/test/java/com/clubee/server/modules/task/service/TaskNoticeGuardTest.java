package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskPriority;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TaskNoticeGuardTest {

	private final UUID clubId = UUID.randomUUID();

	private final UUID viewerId = UUID.randomUUID();

	@Mock
	private TaskRepository taskRepository;

	@Mock
	private TaskService taskService;

	@Mock
	private TaskGuard guard;

	@Test
	void opensOnlyForPeopleWhoCanReadTheTask() {
		Task task = task();
		when(taskRepository.findByIdAndClubId(task.getId(), clubId)).thenReturn(Optional.of(task));
		when(guard.canAccessTaskClub(task, viewerId)).thenReturn(false, true, true);
		when(taskService.activeCollaboratorsOf(task.getId())).thenReturn(Set.of());
		when(guard.canViewTask(task, viewerId, Set.of())).thenReturn(false, true);
		NotificationTarget target = NotificationTarget.task(clubId, task.getId());

		assertThat(denialOf(target)).contains(TaskNoticeGuard.HIDDEN);
		assertThat(denialOf(target)).contains(TaskNoticeGuard.HIDDEN);
		assertThat(denialOf(target)).isEmpty();
	}

	@Test
	void missingTaskIsNotReportedAsHidden() {
		UUID taskId = UUID.randomUUID();
		when(taskRepository.findByIdAndClubId(taskId, clubId)).thenReturn(Optional.empty());

		assertThat(denialOf(NotificationTarget.task(clubId, taskId))).isEmpty();
	}

	private Optional<String> denialOf(NotificationTarget target) {
		return new TaskNoticeGuard(taskRepository, taskService, guard).denialOf(viewerId, target);
	}

	private Task task() {
		Task created = Task.create(clubId, "CLB Guitar", TaskScopeType.CLUB, null, "Thuê loa", "", UUID.randomUUID(),
			UUID.randomUUID(), Instant.parse("2026-11-10T02:00:00Z"), Instant.parse("2026-11-12T10:30:00Z"),
			TaskPriority.MEDIUM);
		ReflectionTestUtils.setField(created, "id", UUID.randomUUID());
		return created;
	}

}
