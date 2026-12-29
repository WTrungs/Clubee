package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.AnnouncementAudienceSource;
import com.clubee.server.modules.notification.api.AudienceGroup;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ClubAudienceSource implements AnnouncementAudienceSource {

	static final String LABEL = "Toàn CLB";

	private final ClubAccess clubAccess;

	private final MembershipQuery membershipQuery;

	@Override
	public AnnouncementAudienceKind kind() {
		return AnnouncementAudienceKind.CLUB;
	}

	@Override
	public List<AudienceGroup> groupsFor(UUID clubId, UUID accountId) {
		if (!clubAccess.can(clubId, accountId, Permission.NOT_01, AccessScope.club())) {
			return List.of();
		}
		List<UUID> roster = membershipQuery.findByStatuses(clubId, MemberStatus.ROSTER).stream()
			.map(MembershipView::accountId)
			.distinct()
			.toList();
		return List.of(new AudienceGroup(AnnouncementAudienceKind.CLUB, clubId, LABEL, roster));
	}

	@Override
	public boolean contains(UUID clubId, UUID scopeId, UUID accountId) {
		return clubId.equals(scopeId) && membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.isPresent();
	}

}
