package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ReminderAudience {

	private final ClubQuery clubQuery;

	private final MembershipQuery membershipQuery;

	boolean clubIsRunning(UUID clubId) {
		return clubQuery.find(clubId).filter(club -> !club.dissolved()).isPresent();
	}

	boolean stillInClub(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId).filter(MembershipView::canAccessClub).isPresent();
	}

}
