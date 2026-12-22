package com.clubee.server.modules.task.service;

import com.clubee.server.common.time.DayRange;
import com.clubee.server.modules.task.api.TaskStatistics;
import com.clubee.server.modules.task.api.TaskTally;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.OpenTaskTotals;
import com.clubee.server.modules.task.repository.TaskCompletion;
import com.clubee.server.modules.task.repository.TaskStatisticsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class TaskStatisticsService implements TaskStatistics {

	private final TaskStatisticsRepository repository;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public TaskTally tallyOf(UUID clubId, UUID ownerId, LocalDate from, LocalDate to) {
		DayRange range = DayRange.of(from, to);
		List<TaskCompletion> completions = repository.findCompletions(clubId, ownerId, range.start(), range.end());
		long late = completions.stream().filter(done -> done.doneAt().isAfter(done.dueAt())).count();
		OpenTaskTotals open = repository.countOpen(clubId, ownerId, TaskStatus.OPEN, Instant.now(clock));
		return new TaskTally(completions.size() - late, late, open.open(), open.overdue());
	}

}
