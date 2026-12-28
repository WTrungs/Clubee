package com.clubee.server.modules.task.service;

import com.clubee.server.modules.task.api.MemberTask;
import com.clubee.server.modules.task.api.MemberTasks;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MemberTasksService implements MemberTasks {

	private final TaskRepository tasks;

	private final TaskGuard guard;

	@Override
	@Transactional(readOnly = true)
	public List<MemberTask> activeInClub(UUID clubId, UUID accountId) {
		return active(tasks.findOpenInClub(clubId, accountId));
	}

	@Override
	@Transactional(readOnly = true)
	public List<MemberTask> activeInSubcommittees(Collection<UUID> subcommitteeIds, UUID accountId) {
		return subcommitteeIds.isEmpty() ? List.of() : active(tasks.findOpenInSubcommittees(subcommitteeIds, accountId));
	}

	private List<MemberTask> active(List<Task> candidates) {
		Map<UUID, Boolean> lockedScopes = new HashMap<>();
		return candidates.stream()
			.filter(task -> task.getScopeId() == null
				|| !lockedScopes.computeIfAbsent(task.getScopeId(), scopeId -> guard.lockReasonOf(task) != null))
			.map(task -> new MemberTask(task.getId(), task.getClubId(), task.getTitle(), task.getOwnerId(),
				task.getAssignerId()))
			.toList();
	}

}
