package com.clubee.server.modules.task.service;

import com.clubee.server.modules.org.api.DepartmentTaskCounts;
import com.clubee.server.modules.org.api.DepartmentTaskQuery;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class DepartmentTaskService implements DepartmentTaskQuery {

	private final TaskRepository tasks;

	private final TaskGuard guard;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, DepartmentTaskCounts> countsOf(UUID clubId, Collection<UUID> departmentIds) {
		if (departmentIds.isEmpty()) {
			return Map.of();
		}
		Instant now = clock.instant();
		int reminderDays = guard.activitySettingsOf(clubId).taskReminderDays();
		return tasks.findOpenInScopes(clubId, TaskScopeType.DEPARTMENT, departmentIds).stream()
			.collect(Collectors.groupingBy(Task::getScopeId, Collectors.collectingAndThen(Collectors.toList(),
				open -> countsOf(open, reminderDays, now))));
	}

	private static DepartmentTaskCounts countsOf(List<Task> open, int reminderDays, Instant now) {
		int overdue = (int) open.stream().filter(task -> task.isOverdue(now)).count();
		int dueSoon = (int) open.stream()
			.filter(task -> TaskDeadlines.isDueSoon(task.getDueAt(), reminderDays, now))
			.count();
		return new DepartmentTaskCounts(open.size(), overdue, dueSoon);
	}

}
