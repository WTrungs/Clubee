package com.clubee.server.modules.contribution.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ContributionGate {

	private final ClubQuery clubQuery;

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	ContributionViewer enter(UUID clubId, UUID accountId) {
		ClubSnapshot club = clubQuery.find(clubId).orElseThrow(ContributionGate::notMember);
		membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(ContributionGate::notMember);
		return new ContributionViewer(club, accountId,
			clubAccess.permissionsAt(clubId, accountId, AccessScope.club()));
	}

	ContributionViewer enter(String clubId, UUID accountId) {
		return enter(QueryParams.uuid(clubId).orElseThrow(ContributionGate::notMember), accountId);
	}

	static void require(ContributionViewer viewer, Permission permission, String detailKey) {
		if (!viewer.has(permission)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail(detailKey);
		}
	}

	static void requireActive(ContributionViewer viewer) {
		if (viewer.club().dissolved()) {
			throw new BusinessException(ErrorCode.CLUB_DISSOLVED);
		}
	}

	private static BusinessException notMember() {
		return new BusinessException(ErrorCode.NOT_A_MEMBER);
	}

}
