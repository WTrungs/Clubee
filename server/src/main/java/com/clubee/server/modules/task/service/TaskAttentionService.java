package com.clubee.server.modules.task.service;

import com.clubee.server.modules.event.api.EventDutyScope;
import com.clubee.server.modules.event.api.EventLifecycle;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.task.api.TaskAttention;
import com.clubee.server.modules.task.api.TaskAttentionQuery;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class TaskAttentionService implements TaskAttentionQuery {

	private final TaskRepository tasks;

	private final MemberEventDuties duties;

	private final EventTaskScopeProvider eventScopes;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, TaskAttention> countFor(UUID accountId, Set<UUID> memberClubIds) {
		List<Task> waiting = tasks.findAwaiting(accountId);
		Map<UUID, EventDutyScope> scopes = duties.describe(waiting.stream()
			.map(Task::getScopeId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet()));
		boolean onlyOwnClubs = waiting.stream().allMatch(task -> memberClubIds.contains(task.getClubId()));
		Set<UUID> staffed = onlyOwnClubs ? Set.of() : eventScopes.staffedEventIds(accountId);
		return waiting.stream()
			.filter(task -> isOpen(scopeOf(task, scopes)))
			.filter(task -> memberClubIds.contains(task.getClubId()) || staffs(staffed, scopeOf(task, scopes)))
			.collect(Collectors.groupingBy(Task::getClubId, Collectors.collectingAndThen(Collectors.toList(),
				club -> tally(club, accountId))));
	}

	private static TaskAttention tally(List<Task> tasks, UUID accountId) {
		int toStart = (int) tasks.stream().filter(task -> TaskAttentionRules.awaitsOwner(task, accountId)).count();
		return new TaskAttention(toStart, tasks.size() - toStart);
	}

	private static EventDutyScope scopeOf(Task task, Map<UUID, EventDutyScope> scopes) {
		return task.getScopeId() == null ? null : scopes.get(task.getScopeId());
	}

	private static boolean isOpen(EventDutyScope scope) {
		return scope == null
			|| scope.lifecycle() != EventLifecycle.CLOSED && scope.lifecycle() != EventLifecycle.CANCELLED;
	}

	private static boolean staffs(Set<UUID> staffedEventIds, EventDutyScope scope) {
		return scope != null && staffedEventIds.contains(scope.eventId());
	}

}
