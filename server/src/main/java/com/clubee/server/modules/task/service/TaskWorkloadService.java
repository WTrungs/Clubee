package com.clubee.server.modules.task.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.api.EventScopeInfo;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.task.dto.TaskPersonRef;
import com.clubee.server.modules.task.dto.TaskScopeRef;
import com.clubee.server.modules.task.dto.TaskTimelineResponse;
import com.clubee.server.modules.task.dto.WorkloadResponse;
import com.clubee.server.modules.task.dto.WorkloadScopeResponse;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TaskWorkloadService {

	private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final int TIMELINE_MAX_DAYS = 92;

	private final TaskRepository taskRepository;

	private final EventTaskScopeProvider eventScopeProvider;

	private final TaskService taskService;

	private final TaskGuard guard;

	private final Clock clock;

	@Transactional(readOnly = true)
	public List<WorkloadScopeResponse> listScopes(UUID clubId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		boolean board = guard.isBoardMember(clubId, accountId);
		List<WorkloadScopeResponse> scopes = new ArrayList<>();
		if (board) {
			scopes.add(new WorkloadScopeResponse("CLUB", null, "Toàn CLB"));
		}
		for (EventScopeInfo info : eventScopeProvider.listManagedEvents(clubId, accountId, board)) {
			if (!info.readOnly()) {
				scopes.add(new WorkloadScopeResponse("EVENT", info.eventId(), info.eventName()));
			}
		}
		return scopes;
	}

	List<WorkloadScopeResponse> requireScopes(UUID clubId, UUID accountId) {
		List<WorkloadScopeResponse> scopes = listScopes(clubId, accountId);
		if (scopes.isEmpty()) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.workload");
		}
		return scopes;
	}

	@Transactional(readOnly = true)
	public WorkloadResponse getWorkload(UUID clubId, UUID accountId, String scopeType, UUID scopeId) {
		List<WorkloadScopeResponse> scopes = requireScopes(clubId, accountId);
		WorkloadScopeResponse picked = pickScope(clubId, scopes, scopeType, scopeId, false);
		Set<UUID> memberIds = new LinkedHashSet<>();
		if ("CLUB".equals(picked.type())) {
			memberIds.addAll(guard.workingMemberIds(clubId));
		}
		else {
			eventScopeProvider.findScope(clubId, "EVENT", picked.id())
				.ifPresent(info -> memberIds.addAll(info.memberIds()));
		}

		List<Task> tasks = tasksInScope(clubId, picked).stream()
			.filter(t -> guard.lockReasonOf(t) == null)
			.toList();
		Map<UUID, Set<UUID>> collabsByTask = taskService.activeCollaboratorsMap(tasks);
		Instant now = Instant.now(clock);
		Map<UUID, int[]> counters = new HashMap<>();
		for (UUID id : memberIds) {
			counters.put(id, new int[3]);
		}
		for (Task task : tasks) {
			if (!task.getStatus().isOpen()) {
				continue;
			}
			int[] ownerCounts = counters.computeIfAbsent(task.getOwnerId(), k -> new int[3]);
			ownerCounts[0]++;
			if (task.isOverdue(now)) {
				ownerCounts[1]++;
			}
			for (UUID collabId : collabsByTask.getOrDefault(task.getId(), Set.of())) {
				counters.computeIfAbsent(collabId, k -> new int[3])[2]++;
			}
		}

		Map<UUID, TaskPersonRef> people = guard.personRefsOf(counters.keySet());
		List<WorkloadResponse.WorkloadRow> rows = counters.entrySet().stream()
			.map(e -> {
				int[] c = e.getValue();
				return new WorkloadResponse.WorkloadRow(
					people.getOrDefault(e.getKey(), new TaskPersonRef(e.getKey(), "")),
					null,
					!guard.isActiveMember(clubId, e.getKey()),
					c[0], c[1], c[2]);
			})
			.sorted(Comparator.comparingInt(WorkloadResponse.WorkloadRow::open).reversed())
			.toList();
		return new WorkloadResponse(picked, rows);
	}

	@Transactional(readOnly = true)
	public TaskTimelineResponse getTimeline(
			UUID clubId, UUID accountId, String scopeType, UUID scopeId, LocalDate from, LocalDate to) {
		List<WorkloadScopeResponse> scopes = requireScopes(clubId, accountId);
		LocalDate startDate = from != null ? from : LocalDate.now(clock).minusDays(7);
		LocalDate endDate = to != null ? to : startDate.plusDays(30);
		return timelineOf(clubId, accountId, scopes, scopeType, scopeId, startDate, endDate);
	}

	TaskTimelineResponse timelineOf(
			UUID clubId,
			UUID accountId,
			List<WorkloadScopeResponse> scopes,
			String scopeType,
			UUID scopeId,
			LocalDate startDate,
			LocalDate endDate) {
		WorkloadScopeResponse picked = pickScope(clubId, scopes, scopeType, scopeId, true);
		if (startDate == null || endDate == null || endDate.isBefore(startDate)
				|| ChronoUnit.DAYS.between(startDate, endDate) >= TIMELINE_MAX_DAYS) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.task.validation")
				.withFieldError("from", "Khoảng ngày timeline không hợp lệ (tối đa 92 ngày).");
		}

		Instant rangeStart = startDate.atStartOfDay(VN_ZONE).toInstant();
		Instant rangeEnd = endDate.plusDays(1).atStartOfDay(VN_ZONE).toInstant();
		List<Task> candidates = tasksInScope(clubId, picked);
		Map<UUID, Set<UUID>> collabsByTask = taskService.activeCollaboratorsMap(candidates);
		List<Task> inScope = candidates.stream()
			.filter(t -> guard.lockReasonOf(t) == null)
			.filter(t -> guard.canViewTask(t, accountId, collabsByTask.getOrDefault(t.getId(), Set.of())))
			.filter(t -> !t.getDueAt().isBefore(rangeStart) && t.getStartAt().isBefore(rangeEnd))
			.sorted(Comparator.comparing(Task::getStartAt).thenComparing(Task::getDueAt))
			.toList();

		Set<UUID> visibleIds = new HashSet<>();
		inScope.forEach(t -> visibleIds.add(t.getId()));
		Map<UUID, List<UUID>> prereqs = taskService.activePrerequisitesMap(inScope);
		Set<UUID> ownerIds = new HashSet<>();
		inScope.forEach(t -> ownerIds.add(t.getOwnerId()));
		Map<UUID, TaskPersonRef> people = guard.personRefsOf(ownerIds);
		Instant now = Instant.now(clock);

		List<TaskTimelineResponse.TimelineTaskItem> items = inScope.stream()
			.map(t -> {
				TaskScopeRef scopeRef = guard.resolveScopeRef(t);
				List<UUID> visiblePrereqs = prereqs.getOrDefault(t.getId(), List.of()).stream()
					.filter(visibleIds::contains)
					.toList();
				return new TaskTimelineResponse.TimelineTaskItem(
					t.getId(),
					t.getClubId(),
					t.getTitle(),
					scopeRef.name(),
					t.getStatus().name(),
					people.getOrDefault(t.getOwnerId(), new TaskPersonRef(t.getOwnerId(), "")),
					t.getStartAt(),
					t.getDueAt(),
					t.isOverdue(now),
					visiblePrereqs,
					t.getVersion(),
					taskService.allowedActionsFor(t, accountId));
			})
			.toList();
		return new TaskTimelineResponse(picked, scopes, startDate, endDate, items);
	}

	private WorkloadScopeResponse pickScope(
			UUID clubId,
			List<WorkloadScopeResponse> allowedScopes,
			String scopeType,
			UUID scopeId,
			boolean allowDefault) {
		if ((scopeType == null || scopeType.isBlank()) && allowDefault) {
			return allowedScopes.getFirst();
		}
		if (scopeType == null || (!"CLUB".equals(scopeType) && !"EVENT".equals(scopeType))
				|| ("EVENT".equals(scopeType) && scopeId == null)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.task.validation")
				.withFieldError("scopeType", "Phạm vi là CLUB hoặc EVENT kèm scopeId.");
		}
		if ("EVENT".equals(scopeType) && eventScopeProvider.findScope(clubId, "EVENT", scopeId).isEmpty()) {
			throw new BusinessException(ErrorCode.SCOPE_NOT_FOUND);
		}
		return allowedScopes.stream()
			.filter(s -> s.type().equals(scopeType) && ("CLUB".equals(scopeType) || scopeId.equals(s.id())))
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.workload"));
	}

	private List<Task> tasksInScope(UUID clubId, WorkloadScopeResponse scope) {
		List<Task> all = taskRepository.findByClubId(clubId);
		if ("CLUB".equals(scope.type())) {
			return all;
		}
		UUID eventId = scope.id();
		return all.stream()
			.filter(t -> {
				if (t.getScopeType() == TaskScopeType.EVENT && eventId.equals(t.getScopeId())) {
					return true;
				}
				if (t.getScopeType() == TaskScopeType.SUBCOMMITTEE) {
					TaskScopeRef ref = guard.resolveScopeRef(t);
					return eventId.equals(ref.eventId());
				}
				return false;
			})
			.toList();
	}

}
