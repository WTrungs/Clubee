package com.clubee.server.modules.task.service;

import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskScopeType;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

final class TaskViewer {

	private final UUID accountId;

	private final ClubAccess clubAccess;

	private final Set<UUID> staffedEventIds;

	private final Map<UUID, Optional<ClubStanding>> standings = new HashMap<>();

	private final Map<UUID, Set<Permission>> eventPermissions = new HashMap<>();

	TaskViewer(UUID accountId, ClubAccess clubAccess, Set<UUID> staffedEventIds) {
		this.accountId = accountId;
		this.clubAccess = clubAccess;
		this.staffedEventIds = staffedEventIds;
	}

	UUID accountId() {
		return accountId;
	}

	Optional<ClubStanding> standingIn(UUID clubId) {
		return standings.computeIfAbsent(clubId, id -> clubAccess.standingOf(id, accountId));
	}

	boolean isRosterMember(UUID clubId) {
		return standingIn(clubId).isPresent();
	}

	boolean enters(Task task, TaskScopes scopes) {
		return isRosterMember(task.getClubId()) || onTeamOf(task, scopes);
	}

	private boolean onTeamOf(Task task, TaskScopes scopes) {
		return task.getScopeType().ofEvent() && staffedEventIds.contains(scopes.eventIdOf(task));
	}

	boolean canView(Task task, Set<UUID> collaboratorIds, TaskScopes scopes) {
		return enters(task, scopes) && (task.getOwnerId().equals(accountId) || task.getAssignerId().equals(accountId)
			|| collaboratorIds.contains(accountId) || scopes.ledBy(task, accountId) || onTeamOf(task, scopes)
			|| can(Permission.TASK_05, task, scopes));
	}

	boolean can(Permission permission, Task task, TaskScopes scopes) {
		boolean inClub = standingIn(task.getClubId())
			.filter(standing -> standing.has(permission,
				task.getScopeType() == TaskScopeType.DEPARTMENT ? task.getScopeId() : null))
			.isPresent();
		return inClub || task.getScopeType().ofEvent() && scopes.eventIdOf(task) != null
			&& eventPermissions.computeIfAbsent(task.getScopeId(), id -> clubAccess.permissionsAt(task.getClubId(),
				accountId, eventScopeOf(task, scopes))).contains(permission);
	}

	private static AccessScope eventScopeOf(Task task, TaskScopes scopes) {
		return task.getScopeType() == TaskScopeType.EVENT ? AccessScope.event(task.getScopeId())
			: AccessScope.subcommittee(task.getScopeId(), scopes.eventIdOf(task));
	}

}
