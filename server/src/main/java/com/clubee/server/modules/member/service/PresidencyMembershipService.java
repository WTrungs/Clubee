package com.clubee.server.modules.member.service;

import com.clubee.server.modules.account.api.PresidencyMemberships;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
class PresidencyMembershipService implements PresidencyMemberships {
	private final MembershipQuery memberships;
	PresidencyMembershipService(MembershipQuery memberships) { this.memberships = memberships; }
	@Override
	public boolean isOfficial(UUID clubId, UUID accountId) {
		return memberships.findCurrent(clubId, accountId).map(member -> member.status() == MemberStatus.ACTIVE).orElse(false);
	}
	@Override
	public List<UUID> officialAccounts(UUID clubId) {
		return memberships.findActiveByClub(clubId).stream().map(member -> member.accountId()).toList();
	}
	@Override
	public List<UUID> clubAccounts(UUID clubId) {
		return memberships.findRosterByClub(clubId).stream().map(member -> member.accountId()).toList();
	}
}
