package com.clubee.server.modules.task.service;

import com.clubee.server.modules.club.api.ClubAction;
import com.clubee.server.modules.club.api.ClubActionSource;
import com.clubee.server.modules.event.api.EventGrants;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class TaskClubActions implements ClubActionSource {

	private static final Map<ClubAction, Permission> NEEDED = new EnumMap<>(Map.of(
		ClubAction.ASSIGN_TASK, Permission.TASK_01,
		ClubAction.VIEW_WORKLOAD, Permission.TASK_06,
		ClubAction.VIEW_TIMELINE, Permission.TASK_07));

	private final TaskGuard guard;

	private final EventTaskScopeProvider events;

	@Override
	public Set<ClubAction> actionsFor(UUID clubId, UUID accountId) {
		Set<ClubAction> actions = EnumSet.noneOf(ClubAction.class);
		guard.viewerOf(accountId).standingIn(clubId).filter(ClubStanding::working).ifPresent(standing -> {
			NEEDED.forEach((action, permission) -> {
				if (standing.has(permission) || !guard.departmentsWith(permission, standing).isEmpty()) {
					actions.add(action);
				}
			});
			if (actions.size() < NEEDED.size()) {
				EventGrants grants = events.grantsInRunningEvents(clubId, accountId);
				NEEDED.forEach((action, permission) -> {
					if (grants.inEvents().contains(permission)
							|| permission == Permission.TASK_01 && grants.inSubcommittees().contains(permission)) {
						actions.add(action);
					}
				});
			}
		});
		return actions;
	}

}
