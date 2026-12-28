package com.clubee.server.modules.statistics.service;

import com.clubee.server.modules.club.api.ClubAction;
import com.clubee.server.modules.club.api.ClubActionSource;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.Permission;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DepartmentReportClubActions implements ClubActionSource {

	private final ClubAccess clubAccess;

	private final DepartmentQuery departments;

	@Override
	public Set<ClubAction> actionsFor(UUID clubId, UUID accountId) {
		boolean views = clubAccess.standingOf(clubId, accountId)
			.filter(standing -> departments.findActive(clubId).stream()
				.anyMatch(department -> standing.has(Permission.RPT_02, department.id())))
			.isPresent();
		return views ? Set.of(ClubAction.VIEW_DEPARTMENT_REPORTS) : Set.of();
	}

}
