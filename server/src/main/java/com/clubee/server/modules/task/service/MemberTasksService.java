package com.clubee.server.modules.task.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.task.api.MemberTask;
import com.clubee.server.modules.task.api.MemberTaskDetail;
import com.clubee.server.modules.task.api.MemberTaskHandover;
import com.clubee.server.modules.task.api.MemberTaskPart;
import com.clubee.server.modules.task.api.MemberTasks;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskChange;
import com.clubee.server.modules.task.entity.TaskChangeField;
import com.clubee.server.modules.task.entity.TaskCollaborator;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.TaskChangeRepository;
import com.clubee.server.modules.task.repository.TaskCollaboratorRepository;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MemberTasksService implements MemberTasks {

	private final TaskRepository tasks;

	private final TaskCollaboratorRepository collaborators;

	private final TaskChangeRepository changes;

	private final TaskGuard guard;

	private final TaskNotices notices;

	private final Clock clock;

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

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, MemberTaskDetail> describe(Collection<UUID> clubIds, Collection<UUID> taskIds) {
		Instant now = Instant.now(clock);
		return taskIds.isEmpty() ? Map.of() : tasks.findByIdIn(taskIds).stream()
			.filter(task -> clubIds.contains(task.getClubId()))
			.collect(Collectors.toMap(Task::getId, task -> new MemberTaskDetail(task.getId(), task.getTitle(),
				task.getOwnerId(), task.getAssignerId(), task.getStatus().name(), progressOf(task.getStatus()),
				task.getDueAt(), task.isOverdue(now), task.getScopeId())));
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> candidatesFor(UUID clubId, UUID taskId, MemberTaskPart part) {
		Task task = tasks.findByIdAndClubId(taskId, clubId).orElse(null);
		if (task == null) {
			return Set.of();
		}
		Set<UUID> working = Set.copyOf(guard.workingMemberIds(clubId));
		if (part == MemberTaskPart.ASSIGNER) {
			return working.stream().filter(id -> reviews(task, id)).collect(Collectors.toSet());
		}
		if (task.getScopeType() == TaskScopeType.DEPARTMENT) {
			return Set.copyOf(guard.departmentMemberIds(clubId, task.getScopeId()));
		}
		return task.getScopeType() == TaskScopeType.CLUB ? working
			: guard.eventScopeOf(clubId, task.getScopeType(), task.getScopeId())
				.map(scope -> Set.copyOf(scope.memberIds()))
				.orElse(Set.of());
	}

	@Override
	@Transactional(readOnly = true)
	public boolean accepts(UUID clubId, UUID taskId, MemberTaskPart part, UUID accountId) {
		return part == MemberTaskPart.ASSIGNER
			? guard.isActiveMember(clubId, accountId) && tasks.findByIdAndClubId(taskId, clubId)
				.filter(task -> reviews(task, accountId))
				.isPresent()
			: candidatesFor(clubId, taskId, part).contains(accountId);
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void handOver(UUID clubId, UUID taskId, MemberTaskHandover handover) {
		Task task = tasks.findByIdAndClubIdForUpdate(taskId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
		if (handover.part() == MemberTaskPart.ASSIGNER) {
			record(task, handover, TaskChangeField.ASSIGNER, task.getAssignerId(), handover.toId());
			task.changeAssigner(handover.toId());
		}
		else {
			record(task, handover, TaskChangeField.OWNER, task.getOwnerId(), handover.toId());
			releaseCollaborator(task, handover);
			task.changeOwner(handover.toId());
		}
		tasks.save(task);
		notices.handedOver(task, handover.toId(), handover.noticeTitle(), handover.actorId());
	}

	private boolean reviews(Task task, UUID accountId) {
		return guard.canInScope(Permission.TASK_01, task.getClubId(), task.getScopeType(), task.getScopeId(), accountId);
	}

	private void releaseCollaborator(Task task, MemberTaskHandover handover) {
		List<TaskCollaborator> active = collaborators.findByTaskIdAndActiveTrue(task.getId());
		active.stream()
			.filter(row -> row.getAccountId().equals(handover.toId()))
			.findFirst()
			.ifPresent(row -> {
				row.setActive(false);
				collaborators.save(row);
				List<UUID> before = active.stream().map(TaskCollaborator::getAccountId).toList();
				record(task, handover, TaskChangeField.COLLABORATORS, before,
					before.stream().filter(id -> !id.equals(handover.toId())).toList());
			});
	}

	private void record(Task task, MemberTaskHandover handover, TaskChangeField field, Object from, Object to) {
		changes.save(TaskChange.of(task.getId(), handover.actorId(), field, from.toString(), to.toString(),
			handover.reason(), Instant.now(clock)));
	}

	private static MemberTaskDetail.Progress progressOf(TaskStatus status) {
		if (status == TaskStatus.CANCELLED) {
			return MemberTaskDetail.Progress.CANCELLED;
		}
		return status == TaskStatus.DONE ? MemberTaskDetail.Progress.DONE : MemberTaskDetail.Progress.OPEN;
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
