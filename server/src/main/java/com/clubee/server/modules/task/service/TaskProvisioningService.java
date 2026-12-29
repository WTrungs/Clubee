package com.clubee.server.modules.task.service;

import com.clubee.server.modules.task.api.TaskProvisioning;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskCollaborator;
import com.clubee.server.modules.task.entity.TaskComment;
import com.clubee.server.modules.task.entity.TaskHistory;
import com.clubee.server.modules.task.entity.TaskOverdueRecord;
import com.clubee.server.modules.task.entity.TaskPrerequisite;
import com.clubee.server.modules.task.entity.TaskPriority;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.TaskCollaboratorRepository;
import com.clubee.server.modules.task.repository.TaskCommentRepository;
import com.clubee.server.modules.task.repository.TaskHistoryRepository;
import com.clubee.server.modules.task.repository.TaskOverdueRecordRepository;
import com.clubee.server.modules.task.repository.TaskPrerequisiteRepository;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class TaskProvisioningService implements TaskProvisioning {

	private final TaskRepository taskRepository;

	private final TaskCollaboratorRepository collaboratorRepository;

	private final TaskPrerequisiteRepository prerequisiteRepository;

	private final TaskHistoryRepository historyRepository;

	private final TaskCommentRepository commentRepository;

	private final TaskOverdueRecordRepository overdueRepository;

	@Override
	@Transactional
	public UUID createTaskIfMissing(SeedTask spec) {
		Optional<Task> existing = taskRepository.findByClubId(spec.clubId()).stream()
			.filter(t -> t.getTitle().equalsIgnoreCase(spec.title()))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		Task task = Task.create(
			spec.clubId(),
			spec.clubName(),
			TaskScopeType.valueOf(spec.scopeType()),
			spec.scopeId(),
			spec.title(),
			spec.description(),
			spec.assignerId(),
			spec.ownerId(),
			spec.startAt(),
			spec.dueAt(),
			TaskPriority.valueOf(spec.priority()));
		TaskStatus target = TaskStatus.valueOf(spec.status());
		switch (target) {
			case IN_PROGRESS -> {
				task.start();
				if (spec.reviewComment() != null) {
					task.requestChanges(spec.reviewComment());
				}
			}
			case PENDING_REVIEW -> {
				task.start();
				task.submit(spec.submissionNote(), spec.submittedAt());
			}
			case DONE -> {
				task.start();
				task.submit(spec.submissionNote(), spec.submittedAt());
				task.approve(spec.reviewComment());
			}
			case CANCELLED -> task.cancel(spec.cancelReason());
			case ASSIGNED -> {
			}
		}
		Task saved = taskRepository.save(task);
		recordSeedHistory(saved, spec, target);
		return saved.getId();
	}

	@Override
	@Transactional
	public void addCollaboratorsIfMissing(UUID taskId, List<UUID> accountIds) {
		Set<UUID> existing = collaboratorRepository.findByTaskId(taskId).stream()
			.map(TaskCollaborator::getAccountId)
			.collect(Collectors.toSet());
		for (UUID accountId : accountIds) {
			if (!existing.contains(accountId)) {
				collaboratorRepository.save(TaskCollaborator.of(taskId, accountId));
			}
		}
	}

	@Override
	@Transactional
	public void addPrerequisiteIfMissing(UUID taskId, UUID prerequisiteTaskId) {
		boolean exists = prerequisiteRepository.findByTaskId(taskId).stream()
			.anyMatch(p -> p.getPrerequisiteTaskId().equals(prerequisiteTaskId));
		if (!exists) {
			prerequisiteRepository.save(TaskPrerequisite.of(taskId, prerequisiteTaskId));
		}
	}

	@Override
	@Transactional
	public void addCommentIfMissing(UUID taskId, UUID authorId, String body, UUID hiddenBy, Instant hiddenAt) {
		boolean exists = commentRepository.findByTaskIdOrderByCreatedAtAscIdAsc(taskId).stream()
			.anyMatch(c -> c.getAuthorId().equals(authorId) && c.getBody().equals(body));
		if (exists) {
			return;
		}
		TaskComment comment = TaskComment.create(taskId, authorId, body);
		if (hiddenBy != null && hiddenAt != null) {
			comment.hide(hiddenBy, hiddenAt);
		}
		commentRepository.save(comment);
	}

	@Override
	@Transactional
	public void addOverdueRecordIfMissing(UUID taskId, Instant dueAt, Instant recordedAt) {
		if (!overdueRepository.existsByTaskIdAndDueAt(taskId, dueAt)) {
			overdueRepository.save(TaskOverdueRecord.of(taskId, dueAt, recordedAt));
		}
	}

	private void recordSeedHistory(Task task, SeedTask spec, TaskStatus target) {
		Instant createdAt = spec.createdAt();
		historyRepository.save(TaskHistory.of(task.getId(), spec.assignerId(), null, TaskStatus.ASSIGNED, null,
			createdAt));
		if (target == TaskStatus.IN_PROGRESS || target == TaskStatus.PENDING_REVIEW || target == TaskStatus.DONE) {
			historyRepository.save(TaskHistory.of(task.getId(), spec.ownerId(), TaskStatus.ASSIGNED,
				TaskStatus.IN_PROGRESS, null, createdAt.plusSeconds(3600)));
		}
		if (target == TaskStatus.PENDING_REVIEW || target == TaskStatus.DONE) {
			historyRepository.save(TaskHistory.of(task.getId(), spec.ownerId(), TaskStatus.IN_PROGRESS,
				TaskStatus.PENDING_REVIEW, spec.submissionNote(), spec.submittedAt()));
		}
		if (target == TaskStatus.DONE) {
			historyRepository.save(TaskHistory.of(task.getId(), spec.assignerId(), TaskStatus.PENDING_REVIEW,
				TaskStatus.DONE, spec.reviewComment(), spec.doneAt()));
		}
		else if (target == TaskStatus.CANCELLED) {
			historyRepository.save(TaskHistory.of(task.getId(), spec.assignerId(), TaskStatus.ASSIGNED,
				TaskStatus.CANCELLED, spec.cancelReason(), createdAt.plusSeconds(7200)));
		}
	}

}
