package com.clubee.server.modules.task.service;

import com.clubee.server.modules.club.api.ClubActionSource;
import com.clubee.server.modules.club.api.ScopedClubAction;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class TaskClubActions implements ClubActionSource {

	private final TaskGuard guard;

	private final EventTaskScopeProvider eventScopeProvider;

	private final TaskWorkloadService workloadService;

	@Override
	@Transactional(readOnly = true)
	public Set<ScopedClubAction> actionsOf(UUID clubId, UUID accountId) {
		Set<ScopedClubAction> actions = EnumSet.noneOf(ScopedClubAction.class);
		if (canAssign(clubId, accountId)) {
			actions.add(ScopedClubAction.ASSIGN_TASK);
		}
		if (!workloadService.listScopes(clubId, accountId).isEmpty()) {
			actions.add(ScopedClubAction.VIEW_WORKLOAD);
			actions.add(ScopedClubAction.VIEW_TIMELINE);
		}
		return actions;
	}

	private boolean canAssign(UUID clubId, UUID accountId) {
		return guard.isActiveMember(clubId, accountId) && (guard.canAssignClubWide(clubId, accountId)
			|| !eventScopeProvider.listAssignableEventScopes(clubId, accountId, false).isEmpty());
	}

}
