package com.clubee.server.modules.contribution.service;

import com.clubee.server.modules.contribution.dto.LeaderboardRowResponse;
import java.util.UUID;

record RankedMember(int rank, MemberTotal member) {

	LeaderboardRowResponse toResponse(UUID viewerId) {
		return new LeaderboardRowResponse(rank, member.person(), null, member.total(),
			member.person().id().equals(viewerId));
	}

}
