package com.clubee.server.modules.contribution.service;

import com.clubee.server.modules.club.api.ClubAction;
import com.clubee.server.modules.club.api.ClubActionSource;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ContributionClubActions implements ClubActionSource {

	private final ClubAccess clubAccess;

	private final ClubQuery clubs;

	@Override
	public Set<ClubAction> actionsFor(UUID clubId, UUID accountId) {
		boolean views = clubAccess.standingOf(clubId, accountId)
			.filter(standing -> standing.has(Permission.KPI_03) || clubs.contributionLeaderboardEnabled(clubId))
			.isPresent();
		return views ? Set.of(ClubAction.VIEW_CONTRIBUTION_LEADERBOARD) : Set.of();
	}

}
