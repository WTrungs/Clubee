package com.clubee.server.modules.task.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.event.api.EventScopeInfo;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.task.dto.ClubTaskFacetsResponse;
import com.clubee.server.modules.task.dto.CreateTaskRequest;
import com.clubee.server.modules.task.dto.TaskChangeEntryResponse;
import com.clubee.server.modules.task.dto.TaskDetailResponse;
import com.clubee.server.modules.task.dto.TaskFacetsResponse;
import com.clubee.server.modules.task.dto.TaskFileRef;
import com.clubee.server.modules.task.dto.TaskHistoryEntryResponse;
import com.clubee.server.modules.task.dto.TaskLinkResponse;
import com.clubee.server.modules.task.dto.TaskOverdueEntryResponse;
import com.clubee.server.modules.task.dto.TaskPersonRef;
import com.clubee.server.modules.task.dto.TaskScopeOptionResponse;
import com.clubee.server.modules.task.dto.TaskScopeRef;
import com.clubee.server.modules.task.dto.TaskSubmissionResponse;
import com.clubee.server.modules.task.dto.TaskSummaryResponse;
import com.clubee.server.modules.task.dto.TaskTransitionRequest;
import com.clubee.server.modules.task.dto.UpdateTaskRequest;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskAttachment;
import com.clubee.server.modules.task.entity.TaskAttachmentKind;
import com.clubee.server.modules.task.entity.TaskChange;
import com.clubee.server.modules.task.entity.TaskChangeField;
import com.clubee.server.modules.task.entity.TaskCollaborator;
import com.clubee.server.modules.task.entity.TaskHistory;
import com.clubee.server.modules.task.entity.TaskOverdueRecord;
import com.clubee.server.modules.task.entity.TaskPrerequisite;
import com.clubee.server.modules.task.entity.TaskPriority;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.entity.TaskSearchText;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.TaskAttachmentRepository;
import com.clubee.server.modules.task.repository.TaskChangeRepository;
import com.clubee.server.modules.task.repository.TaskCollaboratorRepository;
import com.clubee.server.modules.task.repository.TaskHistoryRepository;
import com.clubee.server.modules.task.repository.TaskOverdueRecordRepository;
import com.clubee.server.modules.task.repository.TaskPrerequisiteRepository;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.text.Collator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TaskService {

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private static final int PREREQUISITES_MAX = 10;

	private static final Duration WEEK = Duration.ofDays(7);

	private static final Collator VIETNAMESE = Collator.getInstance(Locale.of("vi"));

	private final TaskRepository taskRepository;

	private final TaskCollaboratorRepository collaboratorRepository;

	private final TaskPrerequisiteRepository prerequisiteRepository;

	private final TaskHistoryRepository historyRepository;

	private final TaskChangeRepository changeRepository;

	private final TaskOverdueRecordRepository overdueRecordRepository;

	private final TaskAttachmentRepository attachmentRepository;

	private final EventTaskScopeProvider eventScopeProvider;

	private final TaskGuard guard;

	private final ContributionLedger contributionLedger;

	private final TaskNotices notices;

	private final ClubMutationLock locks;

	private final Clock clock;

	@Transactional(readOnly = true)
	public TaskFacetsResponse myTaskFacets(UUID accountId) {
		List<Task> mine = loadMyTasks(guard.viewerOf(accountId));
		TaskScopes scopes = guard.scopesOf(mine);
		Map<UUID, String> clubs = new LinkedHashMap<>();
		Map<UUID, TaskFacetsResponse.EventFacetItem> events = new LinkedHashMap<>();
		for (Task task : mine) {
			if (!scopes.isLocked(task)) {
				clubs.putIfAbsent(task.getClubId(), task.getClubName());
			}
			TaskScopeRef scope = scopes.refOf(task);
			if (scope.eventId() != null && scope.eventName() != null) {
				events.putIfAbsent(scope.eventId(),
					new TaskFacetsResponse.EventFacetItem(scope.eventId(), scope.eventName(), task.getClubName()));
			}
		}
		return new TaskFacetsResponse(
			clubs.entrySet().stream().map(e -> new TaskFacetsResponse.ClubFacetItem(e.getKey(), e.getValue())).toList(),
			List.copyOf(events.values()));
	}

	@Transactional(readOnly = true)
	public PageResponse<TaskSummaryResponse> listMyTasks(
			UUID accountId,
			List<String> statuses,
			List<String> priorities,
			String due,
			UUID clubId,
			UUID eventId,
			String q,
			int page,
			int size) {
		TaskViewer viewer = guard.viewerOf(accountId);
		List<Task> mine = loadMyTasks(viewer);
		TaskScopes scopes = guard.scopesOf(mine);
		boolean byEvent = eventId != null;
		List<Task> visible = mine.stream()
			.filter(t -> byEvent || !scopes.isLocked(t))
			.toList();
		return filterAndPage(visible, viewer, scopes, TaskAttentionRules::awaitsOwner, statuses, priorities, due, clubId,
			eventId, null, null, q, page, size);
	}

	@Transactional(readOnly = true)
	public PageResponse<TaskSummaryResponse> listClubTasks(
			UUID clubId,
			UUID viewerId,
			List<String> statuses,
			List<String> priorities,
			String due,
			UUID eventId,
			UUID departmentId,
			UUID assigneeId,
			String q,
			int page,
			int size) {
		TaskViewer viewer = guard.viewerOf(viewerId);
		List<Task> all = taskRepository.findByClubId(clubId);
		TaskScopes scopes = guard.scopesOf(all);
		List<Task> visible = visibleTasks(clubId, viewer, all, activeCollaboratorsMap(all), scopes);
		return filterAndPage(visible, viewer, scopes, TaskAttentionRules::awaits, statuses, priorities, due, null, eventId,
			departmentId, assigneeId, q, page, size);
	}

	private static List<Task> visibleTasks(UUID clubId, TaskViewer viewer, List<Task> all,
			Map<UUID, Set<UUID>> collabsByTask, TaskScopes scopes) {
		List<Task> visible = all.stream()
			.filter(t -> viewer.canView(t, collabsByTask.getOrDefault(t.getId(), Set.of()), scopes))
			.toList();
		if (visible.isEmpty() && !viewer.isRosterMember(clubId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		return visible;
	}

	@Transactional(readOnly = true)
	public ClubTaskFacetsResponse clubTaskFacets(UUID clubId, UUID viewerId) {
		List<Task> all = taskRepository.findByClubId(clubId);
		Map<UUID, Set<UUID>> collabsByTask = activeCollaboratorsMap(all);
		TaskScopes scopes = guard.scopesOf(all);
		Map<UUID, String> departments = new LinkedHashMap<>();
		Map<UUID, String> events = new LinkedHashMap<>();
		Set<UUID> assigneeIds = new LinkedHashSet<>();
		for (Task task : visibleTasks(clubId, guard.viewerOf(viewerId), all, collabsByTask, scopes)) {
			assigneeIds.add(task.getOwnerId());
			assigneeIds.addAll(collabsByTask.getOrDefault(task.getId(), Set.of()));
			TaskScopeRef scope = scopes.refOf(task);
			if (task.getScopeType() == TaskScopeType.DEPARTMENT) {
				departments.putIfAbsent(scope.id(), scope.name());
			}
			if (scope.eventId() != null && scope.eventName() != null) {
				events.putIfAbsent(scope.eventId(), scope.eventName());
			}
		}
		Map<UUID, TaskPersonRef> people = guard.personRefsOf(assigneeIds);
		return new ClubTaskFacetsResponse(
			facetsOf(departments),
			assigneeIds.stream()
				.map(id -> personOf(people, id))
				.sorted(Comparator.comparing(TaskPersonRef::fullName, VIETNAMESE))
				.toList(),
			facetsOf(events));
	}

	private static List<ClubTaskFacetsResponse.FacetOption> facetsOf(Map<UUID, String> names) {
		return names.entrySet().stream()
			.map(entry -> new ClubTaskFacetsResponse.FacetOption(entry.getKey(), entry.getValue()))
			.sorted(Comparator.comparing(ClubTaskFacetsResponse.FacetOption::name, VIETNAMESE))
			.toList();
	}

	@Transactional(readOnly = true)
	public List<TaskScopeOptionResponse> listAssignableScopes(UUID clubId, UUID accountId) {
		Optional<ClubStanding> standing = guard.viewerOf(accountId).standingIn(clubId);
		List<EventScopeInfo> eventScopes = eventScopeProvider.listAssignableEventScopes(clubId, accountId);
		if (standing.isEmpty() && eventScopes.isEmpty()) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		boolean clubWide = standing.filter(member -> member.working() && member.has(Permission.TASK_01)).isPresent();
		List<DepartmentView> departments = standing.map(member -> guard.departmentsWith(Permission.TASK_01, member))
			.orElse(List.of());

		Map<UUID, List<UUID>> membersByDepartment = new HashMap<>();
		departments.forEach(department -> membersByDepartment.put(department.id(),
			guard.departmentMemberIds(clubId, department.id())));
		List<UUID> clubMembers = clubWide ? guard.workingMemberIds(clubId) : List.of();
		Set<UUID> allMemberIds = new HashSet<>(clubMembers);
		membersByDepartment.values().forEach(allMemberIds::addAll);
		eventScopes.forEach(info -> allMemberIds.addAll(info.memberIds()));
		ScopeMembers members = new ScopeMembers(guard.personRefsOf(allMemberIds),
			guard.departmentNamesOf(clubId, allMemberIds), openTaskCounts(clubId));

		int threshold = guard.activitySettingsOf(clubId).taskOverloadThreshold();
		List<TaskScopeOptionResponse> options = new ArrayList<>();
		if (clubWide) {
			options.add(new TaskScopeOptionResponse("CLUB", clubId, "Toàn CLB", null, null, threshold,
				members.optionsOf(clubMembers)));
		}
		for (DepartmentView department : departments) {
			options.add(new TaskScopeOptionResponse("DEPARTMENT", department.id(),
				TaskScopes.departmentLabel(department.name()), null, null, threshold,
				members.optionsOf(membersByDepartment.get(department.id()))));
		}
		for (EventScopeInfo info : eventScopes) {
			String name = "SUBCOMMITTEE".equals(info.scopeType()) ? TaskScopes.subcommitteeLabel(info.scopeName())
				: info.scopeName();
			options.add(new TaskScopeOptionResponse(info.scopeType(), info.scopeId(), name, info.eventId(),
				info.eventName(), threshold, members.optionsOf(info.memberIds())));
		}
		return options;
	}

	private Map<UUID, Integer> openTaskCounts(UUID clubId) {
		List<Task> open = taskRepository.findByClubId(clubId).stream().filter(t -> t.getStatus().isOpen()).toList();
		TaskScopes scopes = guard.scopesOf(open);
		return open.stream()
			.filter(t -> !scopes.isLocked(t))
			.collect(Collectors.toMap(Task::getOwnerId, t -> 1, Integer::sum));
	}

	private record ScopeMembers(Map<UUID, TaskPersonRef> people, Map<UUID, String> departmentNames,
			Map<UUID, Integer> openTasks) {

		List<TaskScopeOptionResponse.ScopeMemberOption> optionsOf(Collection<UUID> accountIds) {
			return accountIds.stream()
				.map(id -> new TaskScopeOptionResponse.ScopeMemberOption(id, personOf(people, id).fullName(),
					departmentNames.get(id), openTasks.getOrDefault(id, 0)))
				.sorted(Comparator.comparing(TaskScopeOptionResponse.ScopeMemberOption::fullName, VIETNAMESE))
				.toList();
		}

	}

	@Transactional(readOnly = true)
	public TaskDetailResponse get(UUID clubId, UUID taskId, UUID viewerId) {
		Task task = taskRepository.findByIdAndClubId(taskId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, viewerId);
				return new BusinessException(ErrorCode.TASK_NOT_FOUND);
			});
		TaskViewer viewer = guard.viewerOf(viewerId);
		TaskScopes scopes = guard.scopesOf(task);
		if (!viewer.enters(task, scopes)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		if (!viewer.canView(task, activeCollaboratorsOf(taskId), scopes)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.view");
		}
		return toDetail(task, viewer, scopes, Instant.now(clock));
	}

	@Transactional
	public TaskDetailResponse create(UUID clubId, UUID actorId, CreateTaskRequest request) {
		locks.acquire(clubId);
		TaskScopeType scopeType = parseScopeType(request.scopeType());
		boolean assigns = scopeType != null && (scopeType == TaskScopeType.CLUB || request.scopeId() != null)
			&& guard.canInScope(Permission.TASK_01, clubId, scopeType, request.scopeId(), actorId);
		if (!assigns) {
			guard.requireRosterMember(clubId, actorId);
		}
		if (scopeType == null || (scopeType != TaskScopeType.CLUB && request.scopeId() == null)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.task.validation")
				.withFieldError("scopeType", "Chọn phạm vi công việc hợp lệ.");
		}
		if (!assigns) {
			throw new BusinessException(ErrorCode.SCOPE_FORBIDDEN);
		}
		Set<UUID> allowedMembers = guard.memberIdsOf(clubId, scopeType, request.scopeId());

		Instant now = Instant.now(clock);
		Map<String, String> errors = new LinkedHashMap<>();
		if (request.title().length() < 3 || request.title().length() > 200) {
			errors.put("title", "Tên việc cần từ 3 đến 200 ký tự.");
		}
		if (request.description().length() > 5000) {
			errors.put("description", "Mô tả tối đa 5000 ký tự.");
		}
		if (request.ownerId() == null || !allowedMembers.contains(request.ownerId())) {
			errors.put("ownerId", "Người chính phải là thành viên đang hoạt động của phạm vi đã chọn.");
		}
		Set<UUID> collabs = new LinkedHashSet<>(request.collaboratorIds());
		if (collabs.contains(null) || collabs.contains(request.ownerId())
				|| collabs.stream().anyMatch(id -> !allowedMembers.contains(id))) {
			errors.put("collaboratorIds", "Người phối hợp phải thuộc phạm vi và khác người chính.");
		}
		if (request.dueAt() == null || !request.dueAt().isAfter(now)) {
			errors.put("dueAt", "Hạn phải sau thời điểm hiện tại.");
		}
		Instant startAt = request.startAt() != null ? request.startAt() : now;
		if (request.dueAt() != null && startAt.isAfter(request.dueAt())) {
			errors.put("startAt", "Thời điểm bắt đầu không được sau hạn hoàn thành.");
		}
		TaskPriority priority = parsePriority(request.priority());
		if (priority == null) {
			errors.put("priority", "Mức ưu tiên không hợp lệ.");
		}
		Set<UUID> prereqIds = new LinkedHashSet<>(request.prerequisiteIds());
		validatePrerequisites(clubId, null, actorId, prereqIds, errors);

		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.task.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		String clubName = guard.clubNameOf(clubId);
		Task draft = Task.create(
			clubId, clubName, scopeType, scopeType == TaskScopeType.CLUB ? null : request.scopeId(),
			request.title(), request.description(), actorId, request.ownerId(), startAt, request.dueAt(), priority);
		skipReminderIfDueSoon(draft, now);
		Task saved = taskRepository.save(draft);

		for (UUID collabId : collabs) {
			collaboratorRepository.save(TaskCollaborator.of(saved.getId(), collabId));
		}
		for (UUID prereqId : prereqIds) {
			prerequisiteRepository.save(TaskPrerequisite.of(saved.getId(), prereqId));
		}
		historyRepository.save(TaskHistory.of(saved.getId(), actorId, null, TaskStatus.ASSIGNED, null, now));
		notices.assigned(saved, collabs, actorId);
		return toDetail(saved, actorId, now);
	}

	private TaskDetailResponse toDetail(Task task, UUID viewerId, Instant now) {
		return toDetail(task, guard.viewerOf(viewerId), guard.scopesOf(task), now);
	}

	@Transactional
	public TaskDetailResponse update(UUID clubId, UUID taskId, UUID actorId, UpdateTaskRequest request) {
		locks.acquire(clubId);
		Task task = taskRepository.findByIdAndClubIdForUpdate(taskId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, actorId);
				return new BusinessException(ErrorCode.TASK_NOT_FOUND);
			});
		if (!guard.canAccessTaskClub(task, actorId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		if (!task.getAssignerId().equals(actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.edit");
		}

		UUID newOwner = request.ownerId() != null ? request.ownerId() : task.getOwnerId();
		Set<UUID> currentCollabs = activeCollaboratorsOf(taskId);
		Set<UUID> newCollabs = request.collaboratorIds() != null
			? new LinkedHashSet<>(request.collaboratorIds())
			: currentCollabs;
		Instant newStart = request.startAt() != null ? request.startAt() : task.getStartAt();
		Instant newDue = request.dueAt() != null ? request.dueAt() : task.getDueAt();
		Set<UUID> currentPrereqs = activePrerequisitesOf(taskId);
		Set<UUID> newPrereqs = request.prerequisiteIds() != null
			? new LinkedHashSet<>(request.prerequisiteIds())
			: currentPrereqs;

		boolean changesOwner = !newOwner.equals(task.getOwnerId());
		boolean changesCollabs = !newCollabs.equals(currentCollabs);
		boolean changesStart = !newStart.equals(task.getStartAt());
		boolean changesDue = !newDue.equals(task.getDueAt());
		boolean changesPrereqs = !newPrereqs.equals(currentPrereqs);
		boolean changesPeople = changesOwner || changesCollabs;

		if (changesPeople && !guard.canInScope(Permission.TASK_02, clubId, task.getScopeType(), task.getScopeId(),
				actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.assign");
		}
		if (changesPrereqs && !guard.isRosterMember(clubId, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.prerequisites");
		}
		TaskGuard.requireVersion(request.version(), task.getVersion());
		if (guard.lockReasonOf(task) != null) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (!task.getStatus().isOpen()) {
			throw new BusinessException(ErrorCode.TASK_CLOSED);
		}

		Set<UUID> scopeMembers = changesPeople
			? guard.memberIdsOf(clubId, task.getScopeType(), task.getScopeId())
			: Set.of();
		Instant now = Instant.now(clock);
		Map<String, String> errors = new LinkedHashMap<>();
		if (changesOwner && !scopeMembers.contains(newOwner)) {
			errors.put("ownerId", "Người chính phải là thành viên đang hoạt động của phạm vi việc.");
		}
		if (newCollabs.contains(newOwner)) {
			errors.put("collaboratorIds", "Người phối hợp phải khác người chính.");
		}
		if (changesCollabs) {
			for (UUID id : newCollabs) {
				if (!currentCollabs.contains(id) && !scopeMembers.contains(id)) {
					errors.put("collaboratorIds", "Người phối hợp mới phải là thành viên đang hoạt động của phạm vi việc.");
					break;
				}
			}
		}
		if (changesDue && !newDue.isAfter(now)) {
			errors.put("dueAt", "Hạn mới phải sau thời điểm hiện tại.");
		}
		if ((changesStart || changesDue) && newStart.isAfter(newDue)) {
			errors.put("startAt", "Thời điểm bắt đầu không được sau hạn hoàn thành.");
		}
		if (changesPrereqs) {
			validatePrerequisites(clubId, taskId, actorId, newPrereqs, errors);
		}
		if (request.reason().length() < REASON_MIN || request.reason().length() > REASON_MAX) {
			errors.put("reason", "Nhập lý do từ 5 đến 500 ký tự.");
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.task.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}
		if (!changesPeople && !changesStart && !changesDue && !changesPrereqs) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.task.validation");
		}

		if (changesOwner) {
			changeRepository.save(TaskChange.of(
				taskId, actorId, TaskChangeField.OWNER, task.getOwnerId().toString(), newOwner.toString(), request.reason(), now));
		}
		if (changesCollabs) {
			syncCollaborators(taskId, newCollabs);
			changeRepository.save(TaskChange.of(
				taskId, actorId, TaskChangeField.COLLABORATORS,
				currentCollabs.toString(), newCollabs.toString(), request.reason(), now));
		}
		if (changesStart) {
			changeRepository.save(TaskChange.of(
				taskId, actorId, TaskChangeField.START_AT, task.getStartAt().toString(), newStart.toString(), request.reason(), now));
		}
		if (changesDue) {
			recordOverdueIfNeeded(task, now);
			changeRepository.save(TaskChange.of(
				taskId, actorId, TaskChangeField.DUE_AT, task.getDueAt().toString(), newDue.toString(), request.reason(), now));
		}
		if (changesPrereqs) {
			syncPrerequisites(taskId, newPrereqs);
			changeRepository.save(TaskChange.of(
				taskId, actorId, TaskChangeField.PREREQUISITES,
				currentPrereqs.toString(), newPrereqs.toString(), request.reason(), now));
		}
		TaskBefore before = new TaskBefore(
			task.getOwnerId(), currentCollabs, task.getStartAt(), task.getDueAt(), changesPrereqs);
		task.updateAssignment(newOwner, newStart, newDue);
		if (changesDue) {
			skipReminderIfDueSoon(task, now);
		}
		taskRepository.save(task);
		notices.updated(task, newCollabs, before, request.reason(), actorId);
		return toDetail(task, actorId, now);
	}

	@Transactional
	public TaskDetailResponse transition(UUID clubId, UUID taskId, UUID actorId, TaskTransitionRequest request) {
		Task task = taskRepository.findByIdAndClubIdForUpdate(taskId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, actorId);
				return new BusinessException(ErrorCode.TASK_NOT_FOUND);
			});
		if (!guard.canAccessTaskClub(task, actorId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}

		String action = request.action();
		switch (action) {
			case "START", "SUBMIT" -> {
				if (!task.getOwnerId().equals(actorId)) {
					throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.owner");
				}
			}
			case "APPROVE", "REQUEST_CHANGES", "CANCEL" -> {
				if (!task.getAssignerId().equals(actorId)) {
					throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.edit");
				}
			}
			default -> throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.task.validation");
		}
		TaskGuard.requireVersion(request.version(), task.getVersion());
		if (guard.lockReasonOf(task) != null) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}

		Instant now = Instant.now(clock);
		TaskStatus from = task.getStatus();
		switch (action) {
			case "START" -> {
				if (from != TaskStatus.ASSIGNED) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				task.start();
				historyRepository.save(TaskHistory.of(taskId, actorId, from, TaskStatus.IN_PROGRESS, null, now));
			}
			case "SUBMIT" -> {
				if (from != TaskStatus.IN_PROGRESS) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				boolean hasNote = !request.note().isEmpty();
				boolean hasFiles = !request.attachmentIds().isEmpty();
				if ((!hasNote && !hasFiles) || request.note().length() > 3000) {
					throw new BusinessException(ErrorCode.VALIDATION)
						.withDetail("error.task.validation")
						.withFieldError("note", "Nhập mô tả kết quả (tối đa 3000 ký tự) hoặc đính kèm tệp.");
				}
				if (hasFiles) {
					Set<UUID> ids = new LinkedHashSet<>(request.attachmentIds());
					List<TaskAttachment> files = attachmentRepository.findByIdInAndTaskIdAndUploadedByAndKind(
						ids, taskId, actorId, TaskAttachmentKind.PENDING);
					if (files.size() != ids.size()) {
						throw new BusinessException(ErrorCode.VALIDATION)
							.withDetail("error.task.validation")
							.withFieldError("attachmentIds", "Tệp đính kèm không hợp lệ.");
					}
					for (TaskAttachment file : files) {
						file.attachToSubmission();
						attachmentRepository.save(file);
					}
				}
				String normalizedNote = hasNote ? request.note() : null;
				recordOverdueIfNeeded(task, now);
				task.submit(normalizedNote, now);
				historyRepository.save(TaskHistory.of(taskId, actorId, from, TaskStatus.PENDING_REVIEW, normalizedNote, now));
			}
			case "APPROVE" -> {
				if (from != TaskStatus.PENDING_REVIEW) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				String raw = !request.reason().isEmpty() ? request.reason() : request.comment();
				String comment = raw.isEmpty() ? null : raw;
				recordOverdueIfNeeded(task, now);
				task.approve(comment);
				historyRepository.save(TaskHistory.of(taskId, actorId, from, TaskStatus.DONE, comment, now));
				contributionLedger.recordTaskDone(
					new ActivityRef(task.getClubId(), ContributionRefType.TASK, taskId, task.getTitle()),
					task.getOwnerId(), task.getDueAt(), now);
			}
			case "REQUEST_CHANGES" -> {
				if (from != TaskStatus.PENDING_REVIEW) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				String comment = !request.reason().isEmpty() ? request.reason() : request.comment();
				if (comment.length() < REASON_MIN || comment.length() > 1000) {
					throw new BusinessException(ErrorCode.VALIDATION)
						.withDetail("error.task.validation")
						.withFieldError("reason", "Nhập yêu cầu chỉnh sửa từ 5 đến 1000 ký tự.");
				}
				task.requestChanges(comment);
				historyRepository.save(TaskHistory.of(taskId, actorId, from, TaskStatus.IN_PROGRESS, comment, now));
				notices.changesRequested(task, actorId);
			}
			case "CANCEL" -> {
				if (!from.isOpen()) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				if (request.reason().length() < REASON_MIN || request.reason().length() > REASON_MAX) {
					throw new BusinessException(ErrorCode.VALIDATION)
						.withDetail("error.task.validation")
						.withFieldError("reason", "Nhập lý do hủy từ 5 đến 500 ký tự.");
				}
				recordOverdueIfNeeded(task, now);
				task.cancel(request.reason());
				historyRepository.save(TaskHistory.of(taskId, actorId, from, TaskStatus.CANCELLED, request.reason(), now));
				notices.cancelled(task, activeCollaboratorsOf(taskId), actorId);
			}
			default -> throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.task.validation");
		}
		taskRepository.save(task);
		return toDetail(task, actorId, now);
	}

	private List<Task> loadMyTasks(TaskViewer viewer) {
		Map<UUID, Task> byId = new LinkedHashMap<>();
		taskRepository.findByOwnerId(viewer.accountId()).forEach(t -> byId.put(t.getId(), t));
		List<UUID> collabTaskIds = collaboratorRepository.findByAccountIdAndActiveTrue(viewer.accountId()).stream()
			.map(TaskCollaborator::getTaskId)
			.filter(id -> !byId.containsKey(id))
			.distinct()
			.toList();
		if (!collabTaskIds.isEmpty()) {
			taskRepository.findByIdIn(collabTaskIds).forEach(t -> byId.put(t.getId(), t));
		}
		TaskScopes scopes = guard.scopesOf(byId.values());
		return byId.values().stream().filter(t -> viewer.enters(t, scopes)).toList();
	}

	private PageResponse<TaskSummaryResponse> filterAndPage(
			List<Task> source,
			TaskViewer viewer,
			TaskScopes scopes,
			BiPredicate<Task, UUID> attention,
			List<String> statuses,
			List<String> priorities,
			String due,
			UUID clubId,
			UUID eventId,
			UUID departmentId,
			UUID assigneeId,
			String q,
			int page,
			int size) {
		Instant now = Instant.now(clock);
		Map<UUID, Set<UUID>> collabsByTask = activeCollaboratorsMap(source);
		Map<UUID, List<UUID>> prereqsByTask = activePrerequisitesMap(source);
		String keyword = q == null ? "" : TaskSearchText.normalize(q);

		List<Task> filtered = new ArrayList<>();
		for (Task task : source) {
			if (statuses != null && !statuses.isEmpty() && !statuses.contains(task.getStatus().name())) {
				continue;
			}
			if (priorities != null && !priorities.isEmpty() && !priorities.contains(task.getPriority().name())) {
				continue;
			}
			if (clubId != null && !task.getClubId().equals(clubId)) {
				continue;
			}
			if (eventId != null && !eventId.equals(scopes.eventIdOf(task))) {
				continue;
			}
			if (departmentId != null
					&& (task.getScopeType() != TaskScopeType.DEPARTMENT || !departmentId.equals(task.getScopeId()))) {
				continue;
			}
			if (assigneeId != null
					&& !task.getOwnerId().equals(assigneeId)
					&& !collabsByTask.getOrDefault(task.getId(), Set.of()).contains(assigneeId)) {
				continue;
			}
			if (!keyword.isEmpty() && !task.getSearchText().contains(keyword)) {
				continue;
			}
			if (due != null && !due.isBlank()) {
				if ("OVERDUE".equals(due) && (scopes.isLocked(task) || !task.isOverdue(now))) {
					continue;
				}
				if ("THIS_WEEK".equals(due)
						&& (task.getDueAt().isBefore(now) || task.getDueAt().isAfter(now.plus(WEEK)))) {
					continue;
				}
				if ("LATER".equals(due) && !task.getDueAt().isAfter(now.plus(WEEK))) {
					continue;
				}
			}
			filtered.add(task);
		}

		filtered.sort(Comparator.comparing((Task t) -> scopes.isLocked(t) || !t.isOverdue(now))
			.thenComparing(Task::getDueAt)
			.thenComparing(Task::getId));
		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 100);
		int total = filtered.size();
		int from = Math.min(safePage * safeSize, total);
		int to = Math.min(from + safeSize, total);
		int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
		List<Task> slice = filtered.subList(from, to);

		Set<UUID> peopleIds = new HashSet<>();
		Set<UUID> allPrereqIds = new HashSet<>();
		for (Task task : slice) {
			peopleIds.add(task.getAssignerId());
			peopleIds.add(task.getOwnerId());
			peopleIds.addAll(collabsByTask.getOrDefault(task.getId(), Set.of()));
			allPrereqIds.addAll(prereqsByTask.getOrDefault(task.getId(), List.of()));
		}
		Map<UUID, TaskPersonRef> people = guard.personRefsOf(peopleIds);
		Map<UUID, Task> prereqTasks = allPrereqIds.isEmpty() ? Map.of()
			: taskRepository.findByIdIn(allPrereqIds).stream().collect(Collectors.toMap(Task::getId, t -> t));

		Map<UUID, ClubActivitySettings> settings = slice.stream()
			.map(Task::getClubId)
			.distinct()
			.collect(Collectors.toMap(Function.identity(), guard::activitySettingsOf));
		List<TaskSummaryResponse> content = slice.stream()
			.map(t -> toSummary(
				t, viewer, scopes, settings.get(t.getClubId()), attention,
				collabsByTask.getOrDefault(t.getId(), Set.of()),
				prereqsByTask.getOrDefault(t.getId(), List.of()),
				prereqTasks, people, now))
			.toList();
		return new PageResponse<>(content, safePage, safeSize, total, totalPages);
	}

	private List<TaskLinkResponse> toLinks(List<Task> tasks, TaskViewer viewer, Instant now) {
		if (tasks.isEmpty()) {
			return List.of();
		}
		TaskScopes scopes = guard.scopesOf(tasks);
		Map<UUID, Set<UUID>> collaborators = activeCollaboratorsMap(tasks);
		Map<UUID, TaskPersonRef> owners = guard.personRefsOf(tasks.stream().map(Task::getOwnerId)
			.collect(Collectors.toSet()));
		return tasks.stream()
			.map(task -> {
				boolean open = viewer.canView(task, collaborators.getOrDefault(task.getId(), Set.of()), scopes);
				return new TaskLinkResponse(task.getId(), task.getClubId(), task.getTitle(), task.getStatus().name(),
					open, open ? scopes.refOf(task).name() : null, open ? personOf(owners, task.getOwnerId()) : null,
					open ? task.getDueAt() : null, open && !scopes.isLocked(task) && task.isOverdue(now));
			})
			.toList();
	}

	private TaskDetailResponse toDetail(Task task, TaskViewer viewer, TaskScopes scopes, Instant now) {
		Set<UUID> collabs = activeCollaboratorsOf(task.getId());
		List<UUID> prereqIds = List.copyOf(activePrerequisitesOf(task.getId()));
		Map<UUID, Task> prereqTasks = prereqIds.isEmpty() ? Map.of()
			: taskRepository.findByIdIn(prereqIds).stream().collect(Collectors.toMap(Task::getId, t -> t));
		List<UUID> depIds = prerequisiteRepository.findByPrerequisiteTaskIdAndActiveTrue(task.getId()).stream()
			.map(TaskPrerequisite::getTaskId)
			.distinct()
			.toList();
		List<TaskLinkResponse> dependents = toLinks(depIds.isEmpty() ? List.of() : taskRepository.findByIdIn(depIds),
			viewer, now);
		List<TaskLinkResponse> prerequisites = toLinks(prereqIds.stream()
			.map(prereqTasks::get)
			.filter(java.util.Objects::nonNull)
			.toList(), viewer, now);

		List<TaskHistory> histories = historyRepository.findByTaskIdOrderByAtDescIdDesc(task.getId());
		List<TaskChange> changes = changeRepository.findByTaskIdOrderByAtDescIdDesc(task.getId());
		List<TaskAttachment> submissionFiles = attachmentRepository
			.findByTaskIdAndKindOrderByCreatedAtAscIdAsc(task.getId(), TaskAttachmentKind.SUBMISSION);

		Set<UUID> peopleIds = new HashSet<>();
		peopleIds.add(task.getAssignerId());
		peopleIds.add(task.getOwnerId());
		peopleIds.addAll(collabs);
		histories.forEach(h -> peopleIds.add(h.getActorId()));
		changes.forEach(c -> peopleIds.add(c.getActorId()));
		Map<UUID, TaskPersonRef> people = guard.personRefsOf(peopleIds);

		TaskSummaryResponse summary = toSummary(task, viewer, scopes, guard.activitySettingsOf(task.getClubId()),
			TaskAttentionRules::awaits, collabs, prereqIds, prereqTasks, people, now);
		TaskSubmissionResponse submission = task.getSubmittedAt() == null
			? null
			: new TaskSubmissionResponse(
				task.getSubmissionNote(),
				submissionFiles.stream().map(f -> new TaskFileRef(f.getId(), f.getFileName(), f.getSizeBytes(), f.getContentType())).toList(),
				task.getSubmittedAt());

		List<TaskOverdueRecord> overdueRecords = overdueRecordRepository
			.findByTaskIdOrderByRecordedAtDescIdDesc(task.getId());
		List<TaskOverdueEntryResponse> overdueHistory = new ArrayList<>();
		boolean currentDueRecorded = false;
		for (TaskOverdueRecord rec : overdueRecords) {
			if (rec.getDueAt().equals(task.getDueAt())) {
				currentDueRecorded = true;
			}
			overdueHistory.add(new TaskOverdueEntryResponse(rec.getDueAt(), rec.getRecordedAt()));
		}
		if (summary.overdue() && !currentDueRecorded) {
			overdueHistory.addFirst(new TaskOverdueEntryResponse(task.getDueAt(), now));
		}

		return new TaskDetailResponse(
			summary.id(), summary.clubId(), summary.clubName(), summary.title(), summary.scope(),
			summary.assigner(), summary.owner(), summary.collaborators(),
			summary.startAt(), summary.dueAt(), summary.prerequisiteIds(), summary.openPrerequisiteCount(),
			summary.priority(), summary.status(), summary.overdue(), summary.dueSoon(), summary.actionRequired(),
			summary.allowedActions(), summary.version(),
			task.getDescription(), submission, task.getReviewComment(),
			scopes.lockReasonOf(task), task.getCancelReason(),
			prerequisites, dependents,
			histories.stream().map(h -> new TaskHistoryEntryResponse(
				h.getId(), h.getAt(), personOf(people, h.getActorId()),
				h.getFromStatus() == null ? null : h.getFromStatus().name(),
				h.getToStatus().name(), h.getNote())).toList(),
			changes.stream().map(c -> new TaskChangeEntryResponse(
				c.getId(), c.getAt(), personOf(people, c.getActorId()),
				c.getField().name(), c.getFromValue(), c.getToValue(), c.getReason())).toList(),
			List.copyOf(overdueHistory),
			task.getCreatedAt());
	}

	void recordOverdueIfNeeded(Task task, Instant now) {
		if (task.isOverdue(now) && !overdueRecordRepository.existsByTaskIdAndDueAt(task.getId(), task.getDueAt())) {
			overdueRecordRepository.save(TaskOverdueRecord.of(task.getId(), task.getDueAt(), now));
		}
	}

	private void skipReminderIfDueSoon(Task task, Instant now) {
		int reminderDays = guard.activitySettingsOf(task.getClubId()).taskReminderDays();
		if (TaskDeadlines.isDueSoon(task.getDueAt(), reminderDays, now)) {
			task.markReminded();
		}
	}

	private TaskSummaryResponse toSummary(
			Task task,
			TaskViewer viewer,
			TaskScopes scopes,
			ClubActivitySettings settings,
			BiPredicate<Task, UUID> attention,
			Set<UUID> collabs,
			List<UUID> prereqs,
			Map<UUID, Task> prereqTasks,
			Map<UUID, TaskPersonRef> people,
			Instant now) {
		boolean locked = scopes.isLocked(task);
		boolean overdue = !locked && task.isOverdue(now);
		boolean dueSoon = !locked && task.getStatus().isOpen()
			&& TaskDeadlines.isDueSoon(task.getDueAt(), settings.taskReminderDays(), now);
		int openPrereqs = (int) prereqs.stream()
			.map(prereqTasks::get)
			.filter(t -> t != null && t.getStatus().isOpen())
			.count();
		List<String> actions = allowedActionsFor(task, viewer, scopes);
		return new TaskSummaryResponse(
			task.getId(), task.getClubId(), task.getClubName(), task.getTitle(),
			scopes.refOf(task),
			personOf(people, task.getAssignerId()),
			personOf(people, task.getOwnerId()),
			collabs.stream().map(id -> personOf(people, id)).toList(),
			task.getStartAt(), task.getDueAt(), prereqs, openPrereqs,
			task.getPriority().name(), task.getStatus().name(),
			overdue, dueSoon, !locked && attention.test(task, viewer.accountId()), actions, task.getVersion());
	}

	List<String> allowedActionsFor(Task task, TaskViewer viewer, TaskScopes scopes) {
		if (scopes.isLocked(task) || !viewer.enters(task, scopes)) {
			return List.of();
		}
		UUID viewerId = viewer.accountId();
		List<String> actions = new ArrayList<>();
		boolean owner = task.getOwnerId().equals(viewerId);
		boolean assigner = task.getAssignerId().equals(viewerId);
		if (owner && task.getStatus() == TaskStatus.ASSIGNED) {
			actions.add("START");
		}
		if (owner && task.getStatus() == TaskStatus.IN_PROGRESS) {
			actions.add("SUBMIT");
		}
		if (assigner && task.getStatus() == TaskStatus.PENDING_REVIEW) {
			actions.add("APPROVE");
			actions.add("REQUEST_CHANGES");
		}
		if (assigner && task.getStatus().isOpen()) {
			actions.add("CANCEL");
			if (viewer.can(Permission.TASK_02, task, scopes)
					&& (task.getScopeType() != TaskScopeType.DEPARTMENT || scopes.isActiveDepartment(task.getScopeId()))) {
				actions.add("REASSIGN");
			}
			actions.add("CHANGE_DUE");
			if (viewer.isRosterMember(task.getClubId())) {
				actions.add("CHANGE_PREREQUISITES");
			}
		}
		return List.copyOf(actions);
	}

	private void validatePrerequisites(
			UUID clubId, UUID selfTaskId, UUID actorId, Set<UUID> prereqIds, Map<String, String> errors) {
		if (prereqIds.isEmpty()) {
			return;
		}
		if (prereqIds.size() > PREREQUISITES_MAX) {
			errors.put("prerequisiteIds", "Tối đa 10 việc tiền đề.");
			return;
		}
		if (prereqIds.contains(null) || (selfTaskId != null && prereqIds.contains(selfTaskId))) {
			errors.put("prerequisiteIds", "Việc tiền đề không hợp lệ.");
			return;
		}
		List<Task> found = taskRepository.findByIdIn(prereqIds);
		if (found.size() != prereqIds.size() || found.stream().anyMatch(t -> !t.getClubId().equals(clubId))) {
			errors.put("prerequisiteIds", "Việc tiền đề phải thuộc cùng CLB.");
			return;
		}
		Map<UUID, Set<UUID>> collabsMap = activeCollaboratorsMap(found);
		TaskViewer viewer = guard.viewerOf(actorId);
		TaskScopes scopes = guard.scopesOf(found);
		for (Task prereq : found) {
			if (prereq.getStatus() == TaskStatus.CANCELLED) {
				errors.put("prerequisiteIds", "Không thể chọn việc tiền đề đã hủy.");
				return;
			}
			if (!viewer.canView(prereq, collabsMap.getOrDefault(prereq.getId(), Set.of()), scopes)) {
				errors.put("prerequisiteIds", "Bạn không có quyền xem một việc tiền đề đã chọn.");
				return;
			}
		}
		if (selfTaskId != null && createsCycle(clubId, selfTaskId, prereqIds)) {
			errors.put("prerequisiteIds", "Danh sách việc tiền đề tạo thành vòng lặp.");
		}
	}

	private boolean createsCycle(UUID clubId, UUID selfTaskId, Set<UUID> newPrereqs) {
		List<Task> clubTasks = taskRepository.findByClubId(clubId);
		Map<UUID, List<UUID>> edges = activePrerequisitesMap(clubTasks);
		Deque<UUID> queue = new ArrayDeque<>(newPrereqs);
		Set<UUID> visited = new HashSet<>();
		while (!queue.isEmpty()) {
			UUID curr = queue.poll();
			if (curr.equals(selfTaskId)) {
				return true;
			}
			if (visited.add(curr)) {
				queue.addAll(edges.getOrDefault(curr, List.of()));
			}
		}
		return false;
	}

	private void syncCollaborators(UUID taskId, Set<UUID> desired) {
		List<TaskCollaborator> existing = collaboratorRepository.findByTaskId(taskId);
		Set<UUID> seen = new HashSet<>();
		for (TaskCollaborator row : existing) {
			seen.add(row.getAccountId());
			boolean shouldBeActive = desired.contains(row.getAccountId());
			if (row.isActive() != shouldBeActive) {
				row.setActive(shouldBeActive);
				collaboratorRepository.save(row);
			}
		}
		for (UUID id : desired) {
			if (!seen.contains(id)) {
				collaboratorRepository.save(TaskCollaborator.of(taskId, id));
			}
		}
	}

	private void syncPrerequisites(UUID taskId, Set<UUID> desired) {
		List<TaskPrerequisite> existing = prerequisiteRepository.findByTaskId(taskId);
		Set<UUID> seen = new HashSet<>();
		for (TaskPrerequisite row : existing) {
			seen.add(row.getPrerequisiteTaskId());
			boolean shouldBeActive = desired.contains(row.getPrerequisiteTaskId());
			if (row.isActive() != shouldBeActive) {
				row.setActive(shouldBeActive);
				prerequisiteRepository.save(row);
			}
		}
		for (UUID id : desired) {
			if (!seen.contains(id)) {
				prerequisiteRepository.save(TaskPrerequisite.of(taskId, id));
			}
		}
	}

	Set<UUID> activeCollaboratorsOf(UUID taskId) {
		return collaboratorRepository.findByTaskIdAndActiveTrue(taskId).stream()
			.map(TaskCollaborator::getAccountId)
			.collect(Collectors.toCollection(LinkedHashSet::new));
	}

	private Set<UUID> activePrerequisitesOf(UUID taskId) {
		return prerequisiteRepository.findByTaskIdAndActiveTrue(taskId).stream()
			.map(TaskPrerequisite::getPrerequisiteTaskId)
			.collect(Collectors.toCollection(LinkedHashSet::new));
	}

	Map<UUID, Set<UUID>> activeCollaboratorsMap(List<Task> tasks) {
		if (tasks.isEmpty()) {
			return Map.of();
		}
		List<UUID> ids = tasks.stream().map(Task::getId).toList();
		Map<UUID, Set<UUID>> map = new HashMap<>();
		for (TaskCollaborator c : collaboratorRepository.findByTaskIdInAndActiveTrue(ids)) {
			map.computeIfAbsent(c.getTaskId(), k -> new LinkedHashSet<>()).add(c.getAccountId());
		}
		return map;
	}

	Map<UUID, List<UUID>> activePrerequisitesMap(List<Task> tasks) {
		if (tasks.isEmpty()) {
			return Map.of();
		}
		List<UUID> ids = tasks.stream().map(Task::getId).toList();
		Map<UUID, List<UUID>> map = new HashMap<>();
		for (TaskPrerequisite p : prerequisiteRepository.findByTaskIdInAndActiveTrue(ids)) {
			map.computeIfAbsent(p.getTaskId(), k -> new ArrayList<>()).add(p.getPrerequisiteTaskId());
		}
		return map;
	}

	private static TaskScopeType parseScopeType(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return TaskScopeType.valueOf(raw);
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static TaskPriority parsePriority(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return TaskPriority.valueOf(raw);
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static TaskPersonRef personOf(Map<UUID, TaskPersonRef> people, UUID accountId) {
		return people.getOrDefault(accountId, new TaskPersonRef(accountId, ""));
	}

}
