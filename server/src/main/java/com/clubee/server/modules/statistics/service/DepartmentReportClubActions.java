package com.clubee.server.modules.statistics.service;

import com.clubee.server.modules.club.api.ClubActionSource;
import com.clubee.server.modules.club.api.ScopedClubAction;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class DepartmentReportClubActions implements ClubActionSource {

	private final DepartmentReportService reportService;

	@Override
	public Set<ScopedClubAction> actionsOf(UUID clubId, UUID accountId) {
		return reportService.departments(clubId, accountId).isEmpty() ? Set.of()
			: Set.of(ScopedClubAction.VIEW_DEPARTMENT_REPORTS);
	}

}
