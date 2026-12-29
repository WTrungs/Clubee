package com.clubee.server.modules.task.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.api.EventScopeInfo;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.task.dto.TaskPersonRef;
import com.clubee.server.modules.task.dto.TaskScopeRef;
import com.clubee.server.modules.task.dto.TaskTimelineResponse;
import com.clubee.server.modules.task.dto.WorkloadResponse;
import com.clubee.server.modules.task.dto.WorkloadScopeResponse;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TaskWorkloadService {

	private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final int TIMELINE_MAX_DAYS = 92;

	private static final String CLUB = "CLUB";

	private static final String DEPARTMENT = "DEPARTMENT";

	private static final String EVENT = "EVENT";

	private final TaskRepository taskRepository;

	private final EventTaskScopeProvider eventScopeProvider;

	private final TaskService taskService;

	private final TaskGuard guard;

	private final Clock clock;

	@Transactional(readOnly = true)
	public List<WorkloadScopeResponse> listScopes(UUID clubId, UUID accountId) {
		return scopesWith(Permission.TASK_06, clubId, accountId);
	}

	private List<WorkloadScopeResponse> scopesWith(Permission permission, UUID clubId, UUID accountId) {
		ClubStanding standing = guard.viewerOf(accountId).standingIn(clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
		List<WorkloadScopeResponse> scopes = new ArrayList<>();
		if (standing.has(permission)) {
			scopes.add(new WorkloadScopeResponse(CLUB, null, "Toàn CLB"));
		}
		for (DepartmentView department : guard.departmentsWith(permission, standing)) {
			scopes.add(new WorkloadScopeResponse(DEPARTMENT, department.id(),
				TaskScopes.departmentLabel(department.name())));
		}
		for (EventScopeInfo info : eventScopeProvider.listManagedEvents(clubId, accountId, permission)) {
			if (!info.readOnly()) {
				scopes.add(new WorkloadScopeResponse(EVENT, info.eventId(), "Sự kiện " + info.eventName()));
			}
		}
		return scopes;
	}

	List<WorkloadScopeResponse> requireTimelineScopes(UUID clubId, UUID accountId) {
		return requireAny(scopesWith(Permission.TASK_07, clubId, accountId), "error.task.forbidden.timeline");
	}

	private static List<WorkloadScopeResponse> requireAny(List<WorkloadScopeResponse> scopes, String detailKey) {
		if (scopes.isEmpty()) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail(detailKey);
		}
		return scopes;
	}

	@Transactional(readOnly = true)
	public WorkloadResponse getWorkload(UUID clubId, UUID accountId, String scopeType, UUID scopeId) {
		List<WorkloadScopeResponse> scopes = requireAny(listScopes(clubId, accountId), "error.task.forbidden.workload");
		WorkloadScopeResponse picked = pickScope(clubId, scopes, scopeType, scopeId, false);
		Map<UUID, MembershipView> roster = guard.rosterOf(clubId).stream()
			.collect(Collectors.toMap(MembershipView::accountId, Function.identity(), (first, second) -> first));
		Map<UUID, String> departmentNames = guard.departmentNamesOf(clubId, roster.keySet());
		Map<UUID, String> details = peopleIn(clubId, picked, roster, departmentNames);

		List<Task> all = taskRepository.findByClubId(clubId);
		TaskScopes taskScopes = guard.scopesOf(all);
		List<Task> tasks = all.stream()
			.filter(t -> inScope(t, picked, taskScopes) && !taskScopes.isLocked(t))
			.toList();
		Map<UUID, Set<UUID>> collabsByTask = taskService.activeCollaboratorsMap(tasks);
		Instant now = Instant.now(clock);
		Map<UUID, int[]> counters = new HashMap<>();
		for (UUID id : details.keySet()) {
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
					details.containsKey(e.getKey()) ? details.get(e.getKey())
						: outsiderNote(picked, roster.containsKey(e.getKey()), departmentNames.get(e.getKey())),
					roster.containsKey(e.getKey()) && roster.get(e.getKey()).status() == MemberStatus.ON_LEAVE,
					c[0], c[1], c[2]);
			})
			.sorted(Comparator.comparingInt(WorkloadResponse.WorkloadRow::open).reversed()
				.thenComparing(Comparator.comparingInt(WorkloadResponse.WorkloadRow::overdue).reversed())
				.thenComparing(row -> row.person().fullName(), Collator.getInstance(Locale.of("vi"))))
			.toList();
		return new WorkloadResponse(picked, rows);
	}

	private Map<UUID, String> peopleIn(UUID clubId, WorkloadScopeResponse scope, Map<UUID, MembershipView> roster,
			Map<UUID, String> departmentNames) {
		if (EVENT.equals(scope.type())) {
			return eventScopeProvider.staffRolesOf(clubId, scope.id());
		}
		Map<UUID, String> people = new LinkedHashMap<>();
		roster.forEach((id, member) -> {
			if (CLUB.equals(scope.type())) {
				people.put(id, departmentNames.get(id));
			}
			else if (scope.id().equals(member.mainDepartmentId())) {
				people.put(id, null);
			}
		});
		return people;
	}

	private static String outsiderNote(WorkloadScopeResponse scope, boolean member, String departmentName) {
		if (!member) {
			return CLUB.equals(scope.type()) ? "Không phải thành viên CLB (CTV hoặc nhân sự CLB đồng tổ chức)"
				: "Không còn thuộc phạm vi";
		}
		return departmentName == null ? "Không còn thuộc phạm vi" : "Nay thuộc ban " + departmentName;
	}

	@Transactional(readOnly = true)
	public TaskTimelineResponse getTimeline(
			UUID clubId, UUID accountId, String scopeType, UUID scopeId, LocalDate from, LocalDate to) {
		List<WorkloadScopeResponse> scopes = requireTimelineScopes(clubId, accountId);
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
		List<Task> candidates = taskRepository.findByClubId(clubId);
		TaskScopes taskScopes = guard.scopesOf(candidates);
		TaskViewer viewer = guard.viewerOf(accountId);
		Map<UUID, Set<UUID>> collabsByTask = taskService.activeCollaboratorsMap(candidates);
		List<Task> inScope = candidates.stream()
			.filter(t -> inScope(t, picked, taskScopes) && !taskScopes.isLocked(t))
			.filter(t -> viewer.canView(t, collabsByTask.getOrDefault(t.getId(), Set.of()), taskScopes))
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
				TaskScopeRef scopeRef = taskScopes.refOf(t);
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
					taskService.allowedActionsFor(t, viewer, taskScopes));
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
		boolean clubWide = CLUB.equals(scopeType);
		if (!clubWide && (scopeId == null || !DEPARTMENT.equals(scopeType) && !EVENT.equals(scopeType))) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.task.validation")
				.withFieldError("scopeType", "Phạm vi là CLUB, hoặc DEPARTMENT, EVENT kèm scopeId.");
		}
		if (!clubWide && !guard.scopeExists(clubId, TaskScopeType.valueOf(scopeType), scopeId)) {
			throw new BusinessException(ErrorCode.SCOPE_NOT_FOUND);
		}
		return allowedScopes.stream()
			.filter(s -> s.type().equals(scopeType) && (clubWide || scopeId.equals(s.id())))
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.scope"));
	}

	private static boolean inScope(Task task, WorkloadScopeResponse scope, TaskScopes taskScopes) {
		return switch (scope.type()) {
			case CLUB -> true;
			case DEPARTMENT -> task.getScopeType() == TaskScopeType.DEPARTMENT && scope.id().equals(task.getScopeId());
			default -> scope.id().equals(taskScopes.eventIdOf(task));
		};
	}

}
