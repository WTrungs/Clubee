package com.clubee.server.modules.task.service;

import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Component
@RequiredArgsConstructor
public class TaskDeadlineScheduler {

	private final TaskRepository taskRepository;

	private final TaskService taskService;

	private final TaskGuard guard;

	private final TaskNotices notices;

	private final TransactionTemplate transactionTemplate;

	private final Clock clock;

	@Scheduled(fixedDelayString = "${clubee.task.deadline-sweep-ms:60000}")
	public void sweep() {
		Instant now = Instant.now(clock);
		Map<UUID, Integer> reminderDays = new HashMap<>();
		Instant dueBefore = TaskDeadlines.windowEnd(TaskDeadlines.REMINDER_DAYS_MAX, now);
		each(taskRepository.findNotReminded(now, dueBefore), task -> {
			int days = reminderDays.computeIfAbsent(task.getClubId(),
				clubId -> guard.activitySettingsOf(clubId).taskReminderDays());
			if (TaskDeadlines.isDueSoon(task.getDueAt(), days, now)) {
				transactionTemplate.executeWithoutResult(status -> remind(task, days, now));
			}
		});
		each(taskRepository.findOverdueNotHandled(now),
			task -> transactionTemplate.executeWithoutResult(status -> reportOverdue(task, now)));
	}

	private void remind(Task candidate, int reminderDays, Instant now) {
		Task task = lock(candidate);
		if (task == null || !task.getStatus().isOpen()
				|| !TaskDeadlines.isDueSoon(task.getDueAt(), reminderDays, now)
				|| taskRepository.markReminded(task.getId()) == 0) {
			return;
		}
		if (guard.lockReasonOf(task) == null) {
			notices.dueSoon(task, stillInvolved(task, task.getOwnerId()));
		}
	}

	private void reportOverdue(Task candidate, Instant now) {
		Task task = lock(candidate);
		if (task == null || !task.isOverdue(now) || taskRepository.markOverdueHandled(task.getId()) == 0) {
			return;
		}
		if (guard.lockReasonOf(task) == null) {
			taskService.recordOverdueIfNeeded(task, now);
			notices.overdue(task, stillInvolved(task, task.getOwnerId(), task.getAssignerId()));
		}
	}

	private Task lock(Task candidate) {
		return taskRepository.findByIdAndClubIdForUpdate(candidate.getId(), candidate.getClubId()).orElse(null);
	}

	private List<UUID> stillInvolved(Task task, UUID... accountIds) {
		return Stream.of(accountIds).distinct().filter(id -> guard.canAccessTaskClub(task, id)).toList();
	}

	private static void each(List<Task> tasks, Consumer<Task> step) {
		for (Task task : tasks) {
			try {
				step.accept(task);
			}
			catch (RuntimeException ex) {
				log.warn("Task deadline sweep failed for task {}: {}", task.getId(), ex.getClass().getName());
			}
		}
	}

}
