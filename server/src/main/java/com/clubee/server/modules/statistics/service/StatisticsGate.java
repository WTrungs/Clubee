package com.clubee.server.modules.statistics.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class StatisticsGate {

	private final ClubQuery clubQuery;

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	ClubSnapshot requireMember(UUID clubId, UUID accountId) {
		ClubSnapshot club = clubQuery.find(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
		membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
		return club;
	}

	ClubSnapshot requireClubReport(UUID clubId, UUID accountId) {
		ClubSnapshot club = requireMember(clubId, accountId);
		if (!clubAccess.can(clubId, accountId, Permission.RPT_01, AccessScope.club())) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.report.forbidden.club");
		}
		return club;
	}

	ClubSnapshot requireEverJoined(String clubId, UUID accountId) {
		return QueryParams.uuid(clubId).flatMap(clubQuery::find)
			.filter(club -> membershipQuery.hasJoined(club.id(), accountId))
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	static ExportFormat requireFormat(String format) {
		Optional<ExportFormat> parsed = ExportFormat.parse(format);
		new FieldErrors().addIf(parsed.isEmpty(), "format", "validation.export.format").throwIfAny();
		return parsed.orElseThrow();
	}

}
