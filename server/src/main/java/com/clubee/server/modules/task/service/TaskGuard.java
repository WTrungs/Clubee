package com.clubee.server.modules.task.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.event.api.EventScopeInfo;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.task.dto.TaskPersonRef;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskScopeType;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class TaskGuard {

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	private final AccountDirectory accountDirectory;

	private final ClubSettingsQuery clubSettingsQuery;

	private final EventTaskScopeProvider eventScopeProvider;

	private final MemberEventDuties duties;

	private final DepartmentQuery departments;

	private final MemberDepartments memberDepartments;

	private final ClubQuery clubs;

	ClubActivitySettings activitySettingsOf(UUID clubId) {
		return clubSettingsQuery.activitySettingsOf(clubId);
	}

	MembershipView requireRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	boolean isRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(MembershipView::canAccessClub)
			.orElse(false);
	}

	boolean isActiveMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(v -> v.status() == MemberStatus.ACTIVE || v.status() == MemberStatus.PROBATION)
			.orElse(false);
	}

	List<UUID> workingMemberIds(UUID clubId) {
		return membershipQuery.findWorkingByClub(clubId).stream()
			.map(MembershipView::accountId)
			.distinct()
			.toList();
	}

	TaskViewer viewerOf(UUID accountId) {
		return new TaskViewer(accountId, clubAccess, eventScopeProvider.staffedEventIds(accountId));
	}

	TaskScopes scopesOf(Collection<Task> tasks) {
		Set<UUID> eventScopeIds = tasks.stream()
			.filter(task -> task.getScopeType().ofEvent())
			.map(Task::getScopeId)
			.collect(Collectors.toSet());
		Map<UUID, ClubDepartment> departmentById = tasks.stream()
			.filter(task -> task.getScopeType() == TaskScopeType.DEPARTMENT)
			.map(Task::getClubId)
			.distinct()
			.flatMap(clubId -> departments.findAll(clubId).stream())
			.collect(Collectors.toMap(ClubDepartment::id, Function.identity()));
		return new TaskScopes(departmentById, eventScopeIds.isEmpty() ? Map.of() : duties.describe(eventScopeIds));
	}

	TaskScopes scopesOf(Task task) {
		return scopesOf(List.of(task));
	}

	boolean canAccessTaskClub(Task task, UUID accountId) {
		return viewerOf(accountId).enters(task, scopesOf(task));
	}

	boolean canViewTask(Task task, UUID viewerId, Set<UUID> collaboratorIds) {
		return viewerOf(viewerId).canView(task, collaboratorIds, scopesOf(task));
	}

	String lockReasonOf(Task task) {
		return scopesOf(task).lockReasonOf(task);
	}

	List<DepartmentView> departmentsWith(Permission permission, ClubStanding standing) {
		return standing.working() ? departments.findActive(standing.clubId()).stream()
			.filter(department -> standing.has(permission, department.id()))
			.toList() : List.of();
	}

	boolean canInScope(Permission permission, UUID clubId, TaskScopeType scopeType, UUID scopeId, UUID accountId) {
		if (scopeType.ofEvent()) {
			return eventScopeProvider.can(permission, clubId, scopeType.name(), scopeId, accountId);
		}
		UUID departmentId = scopeType == TaskScopeType.DEPARTMENT ? scopeId : null;
		return clubAccess.standingOf(clubId, accountId)
			.filter(standing -> standing.working() && standing.has(permission, departmentId))
			.isPresent();
	}

	boolean scopeExists(UUID clubId, TaskScopeType scopeType, UUID scopeId) {
		return scopeType == TaskScopeType.DEPARTMENT ? departments.find(clubId, scopeId).isPresent()
			: eventScopeOf(clubId, scopeType, scopeId).isPresent();
	}

	Set<UUID> memberIdsOf(UUID clubId, TaskScopeType scopeType, UUID scopeId) {
		if (scopeType == TaskScopeType.CLUB) {
			return new HashSet<>(workingMemberIds(clubId));
		}
		if (scopeType == TaskScopeType.DEPARTMENT) {
			ClubDepartment department = departments.findAll(clubId).stream()
				.filter(candidate -> candidate.id().equals(scopeId))
				.findFirst()
				.orElseThrow(() -> new BusinessException(ErrorCode.SCOPE_NOT_FOUND));
			if (department.closed()) {
				throw new BusinessException(ErrorCode.SCOPE_CLOSED);
			}
			return new HashSet<>(departmentMemberIds(clubId, scopeId));
		}
		EventScopeInfo info = eventScopeOf(clubId, scopeType, scopeId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SCOPE_NOT_FOUND));
		if (info.readOnly()) {
			throw new BusinessException(ErrorCode.SCOPE_CLOSED);
		}
		return new HashSet<>(info.memberIds());
	}

	List<UUID> departmentMemberIds(UUID clubId, UUID departmentId) {
		return membershipQuery.findWorkingByClub(clubId).stream()
			.filter(member -> departmentId.equals(member.mainDepartmentId()))
			.map(MembershipView::accountId)
			.distinct()
			.toList();
	}

	List<MembershipView> rosterOf(UUID clubId) {
		return membershipQuery.findRosterByClub(clubId);
	}

	Optional<EventScopeInfo> eventScopeOf(UUID clubId, TaskScopeType scopeType, UUID scopeId) {
		return scopeType.ofEvent() ? eventScopeProvider.findScope(clubId, scopeType.name(), scopeId) : Optional.empty();
	}

	Map<UUID, String> departmentNamesOf(UUID clubId, Collection<UUID> accountIds) {
		return memberDepartments.namesOf(clubId, accountIds);
	}

	Map<UUID, TaskPersonRef> personRefsOf(Collection<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		return accountDirectory.namesOf(accountIds).entrySet().stream()
			.collect(Collectors.toMap(
				Map.Entry::getKey,
				e -> new TaskPersonRef(e.getKey(), e.getValue().fullName())));
	}

	String clubNameOf(UUID clubId) {
		return clubs.find(clubId).map(ClubSnapshot::name).orElse("CLB");
	}

	static void requireVersion(Long requested, long current) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.task.version");
		}
	}

}
