package com.clubee.server.modules.task.service;

import com.clubee.server.common.time.DayRange;
import com.clubee.server.modules.task.api.SubcommitteeTasks;
import com.clubee.server.modules.task.api.TaskProgress;
import com.clubee.server.modules.task.api.TaskStatistics;
import com.clubee.server.modules.task.api.TaskTally;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.OpenTaskTotals;
import com.clubee.server.modules.task.repository.SubcommitteeTaskCount;
import com.clubee.server.modules.task.repository.TaskCompletion;
import com.clubee.server.modules.task.repository.TaskStatisticsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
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
		return talliesOf(clubId, List.of(ownerId), from, to).get(ownerId);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, TaskTally> talliesOf(UUID clubId, Collection<UUID> ownerIds, LocalDate from, LocalDate to) {
		if (ownerIds.isEmpty()) {
			return Map.of();
		}
		DayRange range = DayRange.of(from, to);
		Map<UUID, List<TaskCompletion>> completions = repository
			.findCompletions(clubId, ownerIds, range.start(), range.end()).stream()
			.collect(Collectors.groupingBy(TaskCompletion::ownerId));
		Map<UUID, OpenTaskTotals> open = repository
			.countOpen(clubId, ownerIds, TaskStatus.OPEN, Instant.now(clock)).stream()
			.collect(Collectors.toMap(OpenTaskTotals::ownerId, Function.identity()));
		return ownerIds.stream().distinct().collect(Collectors.toMap(Function.identity(),
			ownerId -> tallyOf(completions.getOrDefault(ownerId, List.of()),
				open.getOrDefault(ownerId, new OpenTaskTotals(ownerId, 0, 0)))));
	}

	@Override
	@Transactional(readOnly = true)
	public SubcommitteeTasks subcommitteeTasks(UUID clubId, Collection<UUID> subcommitteeIds) {
		if (subcommitteeIds.isEmpty()) {
			return new SubcommitteeTasks(Map.of(), Map.of());
		}
		List<SubcommitteeTaskCount> counts = repository.countBySubcommittee(clubId, subcommitteeIds,
			Instant.now(clock));
		return new SubcommitteeTasks(progressBy(counts, SubcommitteeTaskCount::subcommitteeId),
			progressBy(counts, SubcommitteeTaskCount::ownerId));
	}

	private static TaskTally tallyOf(List<TaskCompletion> completions, OpenTaskTotals open) {
		long late = completions.stream().filter(done -> done.doneAt().isAfter(done.dueAt())).count();
		return new TaskTally(completions.size() - late, late, open.open(), open.overdue());
	}

	private static Map<UUID, TaskProgress> progressBy(List<SubcommitteeTaskCount> counts,
		Function<SubcommitteeTaskCount, UUID> key) {
		return counts.stream().collect(Collectors.toMap(key, TaskStatisticsService::progressOf, TaskProgress::plus));
	}

	private static TaskProgress progressOf(SubcommitteeTaskCount count) {
		TaskStatus status = count.status();
		return new TaskProgress(count.total(), status == TaskStatus.ASSIGNED ? count.total() : 0,
			status == TaskStatus.IN_PROGRESS ? count.total() : 0,
			status == TaskStatus.PENDING_REVIEW ? count.total() : 0, status == TaskStatus.DONE ? count.total() : 0,
			status.isOpen() ? count.pastDue() : 0);
	}

}
