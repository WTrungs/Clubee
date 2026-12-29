package com.clubee.server.modules.task.service;

import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetGuard;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class TaskNoticeGuard implements NotificationTargetGuard {

	static final String HIDDEN = "error.notification.taskHidden";

	private final TaskRepository taskRepository;

	private final TaskService taskService;

	private final TaskGuard guard;

	@Override
	public Set<NotificationTargetType> types() {
		return EnumSet.of(NotificationTargetType.TASK);
	}

	@Override
	public Optional<String> denialOf(UUID accountId, NotificationTarget target) {
		return QueryParams.uuid(target.id())
			.flatMap(id -> taskRepository.findByIdAndClubId(id, target.clubId()))
			.filter(task -> !canView(task, accountId))
			.map(task -> HIDDEN);
	}

	private boolean canView(Task task, UUID accountId) {
		return guard.canAccessTaskClub(task, accountId)
			&& guard.canViewTask(task, accountId, taskService.activeCollaboratorsOf(task.getId()));
	}

}
