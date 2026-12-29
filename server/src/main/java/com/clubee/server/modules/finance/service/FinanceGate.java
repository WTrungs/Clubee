package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.finance.api.EventFundAccess;
import com.clubee.server.modules.finance.api.EventFundSource;
import com.clubee.server.modules.finance.entity.Fund;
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

	private final EventFundSource eventFundSource;

	private final ClubMutationLock locks;

	FinanceViewer enter(UUID clubId, UUID accountId) {
		ClubSnapshot club = clubQuery.find(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
		return viewerOf(club, accountId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	Optional<FinanceViewer> tryEnter(UUID clubId, UUID accountId) {
		return clubQuery.find(clubId).flatMap(club -> viewerOf(club, accountId));
	}

	FinanceViewer enterForWrite(UUID clubId, UUID accountId) {
		locks.acquire(clubId);
		FinanceViewer viewer = enter(clubId, accountId);
		if (viewer.club().dissolved()) {
			throw new BusinessException(ErrorCode.CLUB_DISSOLVED);
		}
		return viewer;
	}

	Set<Permission> permissionsAnywhere(UUID clubId, UUID accountId) {
		return clubAccess.permissionsAnywhere(clubId, accountId, EnumSet.allOf(PositionRole.class));
	}

	private Optional<FinanceViewer> viewerOf(ClubSnapshot club, UUID accountId) {
		boolean member = membershipQuery.findCurrent(club.id(), accountId)
			.filter(MembershipView::canAccessClub)
			.isPresent();
		EventFundAccess events = eventFundSource.accessOf(club.id(), accountId);
		if (!member) {
			return events.visibleEventIds().isEmpty() ? Optional.empty()
				: Optional.of(new FinanceViewer(club, accountId, false, Set.of(), Set.of(), events));
		}
		return Optional.of(new FinanceViewer(club, accountId, true,
			clubAccess.permissionsAt(club.id(), accountId, AccessScope.club()),
			clubAccess.permissionsAnywhere(club.id(), accountId, DEPARTMENT_LEADS), events));
	}

	static void forbidFund(Fund fund) {
		forbid(fund.isGeneral() ? "error.finance.forbidden.viewGeneralFund"
			: "error.finance.forbidden.viewEventFund");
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
