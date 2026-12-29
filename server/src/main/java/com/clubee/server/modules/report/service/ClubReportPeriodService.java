package com.clubee.server.modules.report.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriods;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClubReportPeriodService {

	private static final Set<PositionRole> DEPARTMENT_LEADS = EnumSet.of(PositionRole.DEPARTMENT_HEAD,
		PositionRole.DEPARTMENT_VICE_HEAD);

	private final ClubQuery clubQuery;

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	private final ReportPeriodApi periodApi;

	@Transactional(readOnly = true)
	public ReportPeriods periods(UUID clubId, UUID accountId) {
		clubQuery.find(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
		membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
		boolean board = clubAccess.can(clubId, accountId, Permission.RPT_01, AccessScope.club());
		if (!board && clubAccess.accessOf(clubId, accountId).roles().stream().noneMatch(DEPARTMENT_LEADS::contains)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.report.forbidden.periods");
		}
		return periodApi.periods(clubId);
	}

}
