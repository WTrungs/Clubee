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
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
		List<Task> mine = loadMyTasks(accountId);
		Map<UUID, String> clubs = new LinkedHashMap<>();
		Map<UUID, TaskFacetsResponse.EventFacetItem> events = new LinkedHashMap<>();
		for (Task task : mine) {
			if (guard.lockReasonOf(task) == null) {
				clubs.putIfAbsent(task.getClubId(), task.getClubName());
			}
			TaskScopeRef scope = guard.resolveScopeRef(task);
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
		List<Task> mine = loadMyTasks(accountId);
		boolean byEvent = eventId != null;
		List<Task> visible = mine.stream()
			.filter(t -> byEvent || guard.lockReasonOf(t) == null)
			.toList();
		return filterAndPage(visible, accountId, statuses, priorities, due, clubId, eventId, null, q, page, size);
	}

	@Transactional(readOnly = true)
	public PageResponse<TaskSummaryResponse> listClubTasks(
			UUID clubId,
			UUID viewerId,
			List<String> statuses,
			List<String> priorities,
			String due,
			UUID eventId,
			UUID assigneeId,
			String q,
			int page,
			int size) {
		boolean rosterMember = guard.isRosterMember(clubId, viewerId);
		List<Task> all = taskRepository.findByClubId(clubId);
		Map<UUID, Set<UUID>> collabsByTask = activeCollaboratorsMap(all);
		List<Task> visible = all.stream()
			.filter(t -> (rosterMember || guard.isEventParticipantForTask(t, viewerId))
				&& guard.canViewTask(t, viewerId, collabsByTask.getOrDefault(t.getId(), Set.of())))
			.toList();
		if (!rosterMember && visible.isEmpty()) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		return filterAndPage(visible, viewerId, statuses, priorities, due, null, eventId, assigneeId, q, page, size);
	}

	@Transactional(readOnly = true)
	public ClubTaskFacetsResponse clubTaskFacets(UUID clubId, UUID viewerId) {
		boolean rosterMember = guard.isRosterMember(clubId, viewerId);
		List<Task> all = taskRepository.findByClubId(clubId);
		Map<UUID, Set<UUID>> collabsByTask = activeCollaboratorsMap(all);
		Map<UUID, String> events = new LinkedHashMap<>();
		Set<UUID> assigneeIds = new LinkedHashSet<>();
		int visibleCount = 0;
		for (Task task : all) {
			Set<UUID> collabs = collabsByTask.getOrDefault(task.getId(), Set.of());
			if ((!rosterMember && !guard.isEventParticipantForTask(task, viewerId))
					|| !guard.canViewTask(task, viewerId, collabs)) {
				continue;
			}
			visibleCount++;
			assigneeIds.add(task.getOwnerId());
			assigneeIds.addAll(collabs);
			TaskScopeRef scope = guard.resolveScopeRef(task);
			if (scope.eventId() != null && scope.eventName() != null) {
				events.putIfAbsent(scope.eventId(), scope.eventName());
			}
		}
		if (!rosterMember && visibleCount == 0) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		Map<UUID, TaskPersonRef> people = guard.personRefsOf(assigneeIds);
		return new ClubTaskFacetsResponse(
			List.of(),
			assigneeIds.stream().map(id -> people.getOrDefault(id, new TaskPersonRef(id, ""))).toList(),
			events.entrySet().stream().map(e -> new ClubTaskFacetsResponse.FacetOption(e.getKey(), e.getValue())).toList());
	}

	@Transactional(readOnly = true)
	public List<TaskScopeOptionResponse> listAssignableScopes(UUID clubId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		boolean clubWide = guard.canAssignClubWide(clubId, accountId);
		int threshold = guard.activitySettingsOf(clubId).taskOverloadThreshold();
		Map<UUID, Integer> openByOwner = new HashMap<>();
		for (Task t : taskRepository.findByClubId(clubId)) {
			if (t.getStatus().isOpen() && guard.lockReasonOf(t) == null) {
				openByOwner.merge(t.getOwnerId(), 1, Integer::sum);
			}
		}

		List<TaskScopeOptionResponse> options = new ArrayList<>();
		Set<UUID> allMemberIds = new HashSet<>();
		List<UUID> clubMembers = clubWide ? guard.workingMemberIds(clubId) : List.of();
		allMemberIds.addAll(clubMembers);

		List<EventScopeInfo> eventScopes = eventScopeProvider.listAssignableEventScopes(clubId, accountId, clubWide);
		for (EventScopeInfo info : eventScopes) {
			allMemberIds.addAll(info.memberIds());
		}
		Map<UUID, TaskPersonRef> people = guard.personRefsOf(allMemberIds);

		if (clubWide) {
			options.add(new TaskScopeOptionResponse(
				"CLUB", null, "Toàn CLB", null, null, threshold,
				clubMembers.stream().map(id -> new TaskScopeOptionResponse.ScopeMemberOption(
					id, personOf(people, id).fullName(), null, openByOwner.getOrDefault(id, 0))).toList()));
		}
		for (EventScopeInfo info : eventScopes) {
			options.add(new TaskScopeOptionResponse(
				info.scopeType(), info.scopeId(), info.scopeName(), info.eventId(), info.eventName(), threshold,
				info.memberIds().stream().map(id -> new TaskScopeOptionResponse.ScopeMemberOption(
					id, personOf(people, id).fullName(), null, openByOwner.getOrDefault(id, 0))).toList()));
		}
		return options;
	}

	@Transactional(readOnly = true)
	public TaskDetailResponse get(UUID clubId, UUID taskId, UUID viewerId) {
		Task task = taskRepository.findByIdAndClubId(taskId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, viewerId);
				return new BusinessException(ErrorCode.TASK_NOT_FOUND);
			});
		if (!guard.canAccessTaskClub(task, viewerId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		Set<UUID> collabs = activeCollaboratorsOf(taskId);
		if (!guard.canViewTask(task, viewerId, collabs)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.view");
		}
		return toDetail(task, viewerId, Instant.now(clock));
	}

	@Transactional
	public TaskDetailResponse create(UUID clubId, UUID actorId, CreateTaskRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		TaskScopeType scopeType = parseScopeType(request.scopeType());
		if (scopeType == null || (scopeType != TaskScopeType.CLUB && request.scopeId() == null)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.task.validation")
				.withFieldError("scopeType", "Chọn phạm vi công việc hợp lệ.");
		}
		if (!guard.canAssignInScope(clubId, scopeType, request.scopeId(), actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.assign");
		}
		Set<UUID> allowedMembers = resolveScopeMemberIds(clubId, scopeType, request.scopeId());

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

		String clubName = guard.resolveClubName(clubId, actorId);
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

	@Transactional
	public TaskDetailResponse update(UUID clubId, UUID taskId, UUID actorId, UpdateTaskRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Task task = taskRepository.findByIdAndClubIdForUpdate(taskId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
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

		if (changesPeople && !guard.canAssignInScope(clubId, task.getScopeType(), task.getScopeId(), actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.assign");
		}
		TaskGuard.requireVersion(request.version(), task.getVersion());
		if (guard.lockReasonOf(task) != null) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (!task.getStatus().isOpen()) {
			throw new BusinessException(ErrorCode.TASK_CLOSED);
		}

		Set<UUID> scopeMembers = changesPeople
			? resolveScopeMemberIds(clubId, task.getScopeType(), task.getScopeId())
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

	private List<Task> loadMyTasks(UUID accountId) {
		Map<UUID, Task> byId = new LinkedHashMap<>();
		for (Task t : taskRepository.findByOwnerId(accountId)) {
			if (guard.canAccessTaskClub(t, accountId)) {
				byId.put(t.getId(), t);
			}
		}
		List<UUID> collabTaskIds = collaboratorRepository.findByAccountIdAndActiveTrue(accountId).stream()
			.map(TaskCollaborator::getTaskId)
			.filter(id -> !byId.containsKey(id))
			.distinct()
			.toList();
		if (!collabTaskIds.isEmpty()) {
			for (Task t : taskRepository.findByIdIn(collabTaskIds)) {
				if (guard.canAccessTaskClub(t, accountId)) {
					byId.put(t.getId(), t);
				}
			}
		}
		return new ArrayList<>(byId.values());
	}

	private PageResponse<TaskSummaryResponse> filterAndPage(
			List<Task> source,
			UUID viewerId,
			List<String> statuses,
			List<String> priorities,
			String due,
			UUID clubId,
			UUID eventId,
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
			if (eventId != null) {
				TaskScopeRef scope = guard.resolveScopeRef(task);
				if (!eventId.equals(scope.eventId())) {
					continue;
				}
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
				if ("OVERDUE".equals(due) && !task.isOverdue(now)) {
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

		filtered.sort(Comparator.comparing((Task t) -> !t.isOverdue(now)).thenComparing(Task::getDueAt));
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

		List<TaskSummaryResponse> content = slice.stream()
			.map(t -> toSummary(
				t, viewerId,
				collabsByTask.getOrDefault(t.getId(), Set.of()),
				prereqsByTask.getOrDefault(t.getId(), List.of()),
				prereqTasks, people, now))
			.toList();
		return new PageResponse<>(content, safePage, safeSize, total, totalPages);
	}

	private TaskDetailResponse toDetail(Task task, UUID viewerId, Instant now) {
		Set<UUID> collabs = activeCollaboratorsOf(task.getId());
		List<UUID> prereqIds = List.copyOf(activePrerequisitesOf(task.getId()));
		Map<UUID, Task> prereqTasks = prereqIds.isEmpty() ? Map.of()
			: taskRepository.findByIdIn(prereqIds).stream().collect(Collectors.toMap(Task::getId, t -> t));
		List<UUID> depIds = prerequisiteRepository.findByPrerequisiteTaskIdAndActiveTrue(task.getId()).stream()
			.map(TaskPrerequisite::getTaskId)
			.distinct()
			.toList();
		List<TaskLinkResponse> dependents = depIds.isEmpty() ? List.of()
			: taskRepository.findByIdIn(depIds).stream()
				.map(t -> new TaskLinkResponse(t.getId(), t.getTitle(), t.getStatus().name()))
				.toList();
		List<TaskLinkResponse> prerequisites = prereqIds.stream()
			.map(prereqTasks::get)
			.filter(java.util.Objects::nonNull)
			.map(t -> new TaskLinkResponse(t.getId(), t.getTitle(), t.getStatus().name()))
			.toList();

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

		TaskSummaryResponse summary = toSummary(task, viewerId, collabs, prereqIds, prereqTasks, people, now);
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
			guard.lockReasonOf(task), task.getCancelReason(),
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
			UUID viewerId,
			Set<UUID> collabs,
			List<UUID> prereqs,
			Map<UUID, Task> prereqTasks,
			Map<UUID, TaskPersonRef> people,
			Instant now) {
		ClubActivitySettings settings = guard.activitySettingsOf(task.getClubId());
		boolean locked = guard.lockReasonOf(task) != null;
		boolean overdue = !locked && task.isOverdue(now);
		boolean dueSoon = !locked && task.getStatus().isOpen()
			&& TaskDeadlines.isDueSoon(task.getDueAt(), settings.taskReminderDays(), now);
		int openPrereqs = (int) prereqs.stream()
			.map(prereqTasks::get)
			.filter(t -> t != null && t.getStatus().isOpen())
			.count();
		List<String> actions = allowedActionsFor(task, viewerId);
		boolean actionRequired = (task.getOwnerId().equals(viewerId)
				&& (task.getStatus() == TaskStatus.ASSIGNED || task.getStatus() == TaskStatus.IN_PROGRESS))
			|| (task.getAssignerId().equals(viewerId) && task.getStatus() == TaskStatus.PENDING_REVIEW);
		return new TaskSummaryResponse(
			task.getId(), task.getClubId(), task.getClubName(), task.getTitle(),
			guard.resolveScopeRef(task),
			personOf(people, task.getAssignerId()),
			personOf(people, task.getOwnerId()),
			collabs.stream().map(id -> personOf(people, id)).toList(),
			task.getStartAt(), task.getDueAt(), prereqs, openPrereqs,
			task.getPriority().name(), task.getStatus().name(),
			overdue, dueSoon, !locked && actionRequired, actions, task.getVersion());
	}

	List<String> allowedActionsFor(Task task, UUID viewerId) {
		if (guard.lockReasonOf(task) != null) {
			return List.of();
		}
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
			if (guard.canAssignInScope(task.getClubId(), task.getScopeType(), task.getScopeId(), viewerId)) {
				actions.add("REASSIGN");
			}
			actions.add("CHANGE_DUE");
		}
		return List.copyOf(actions);
	}

	private Set<UUID> resolveScopeMemberIds(UUID clubId, TaskScopeType scopeType, UUID scopeId) {
		if (scopeType == TaskScopeType.CLUB) {
			return new HashSet<>(guard.workingMemberIds(clubId));
		}
		EventScopeInfo info = guard.eventScopeOf(clubId, scopeType, scopeId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SCOPE_NOT_FOUND));
		if (info.readOnly()) {
			throw new BusinessException(ErrorCode.SCOPE_CLOSED);
		}
		return new HashSet<>(info.memberIds());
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
		for (Task prereq : found) {
			if (prereq.getStatus() == TaskStatus.CANCELLED) {
				errors.put("prerequisiteIds", "Không thể chọn việc tiền đề đã hủy.");
				return;
			}
			if (!guard.canViewTask(prereq, actorId, collabsMap.getOrDefault(prereq.getId(), Set.of()))) {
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
