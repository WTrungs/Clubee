package com.clubee.server.modules.contribution.service;

import com.clubee.server.modules.club.api.ClubActionSource;
import com.clubee.server.modules.club.api.ScopedClubAction;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class LeaderboardClubActions implements ClubActionSource {

	private final ContributionService contributionService;

	@Override
	public Set<ScopedClubAction> actionsOf(UUID clubId, UUID accountId) {
		return contributionService.canViewLeaderboard(clubId, accountId)
			? Set.of(ScopedClubAction.VIEW_CONTRIBUTION_LEADERBOARD) : Set.of();
	}

}
