package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class FinanceGate {

	private static final Set<PositionRole> DEPARTMENT_LEADS = EnumSet.of(PositionRole.DEPARTMENT_HEAD,
		PositionRole.DEPARTMENT_VICE_HEAD);

	private final ClubQuery clubQuery;

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	FinanceViewer enter(UUID clubId, UUID accountId) {
		ClubSnapshot club = clubQuery.find(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
		membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
		return viewerOf(club, accountId);
	}

	Optional<FinanceViewer> tryEnter(UUID clubId, UUID accountId) {
		return clubQuery.find(clubId)
			.filter(club -> membershipQuery.findCurrent(clubId, accountId).filter(MembershipView::canAccessClub)
				.isPresent())
			.map(club -> viewerOf(club, accountId));
	}

	FinanceViewer enterForWrite(UUID clubId, UUID accountId) {
		FinanceViewer viewer = enter(clubId, accountId);
		if (viewer.club().dissolved()) {
			throw new BusinessException(ErrorCode.CLUB_DISSOLVED);
		}
		return viewer;
	}

	Set<Permission> permissionsAnywhere(UUID clubId, UUID accountId) {
		return clubAccess.permissionsAnywhere(clubId, accountId, EnumSet.allOf(PositionRole.class));
	}

	private FinanceViewer viewerOf(ClubSnapshot club, UUID accountId) {
		return new FinanceViewer(club, accountId, clubAccess.permissionsAt(club.id(), accountId, AccessScope.club()),
			clubAccess.permissionsAnywhere(club.id(), accountId, DEPARTMENT_LEADS));
	}

	static void forbid(String detailKey) {
		throw new BusinessException(ErrorCode.FORBIDDEN).withDetail(detailKey);
	}

	static void requireVersion(Long requested, long current, String detailKey) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail(detailKey);
		}
	}

}
