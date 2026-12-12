package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.attendance.dto.AttendancePersonRef;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PermissionKey;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class SessionGuard {

	static final int REGISTRATION_CANCEL_HOURS = 24;

	static final int ATTENDANCE_LEAD_MINUTES = 15;

	static final int ATTENDANCE_QR_ROTATE_SECONDS = 30;

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	private final AccountDirectory accountDirectory;

	MembershipView requireRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	boolean isActiveMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(view -> view.status() == MemberStatus.ACTIVE || view.status() == MemberStatus.PROBATION)
			.orElse(false);
	}

	boolean managesClubSessions(UUID clubId, UUID accountId) {
		return clubAccess.accessOf(clubId, accountId).can(PermissionKey.MANAGE_SESSIONS);
	}

	boolean managesSession(Session session, UUID accountId) {
		return (session.getCreatedBy().equals(accountId) && isActiveMember(session.getClubId(), accountId))
			|| managesClubSessions(session.getClubId(), accountId);
	}

	void requireSessionManager(Session session, UUID accountId) {
		if (!managesSession(session, accountId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.session.forbidden.manage");
		}
	}

	Map<UUID, AttendancePersonRef> personRefsOf(Collection<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		return accountDirectory.namesOf(accountIds).entrySet().stream()
			.collect(Collectors.toMap(
				Map.Entry::getKey,
				entry -> new AttendancePersonRef(entry.getKey(), entry.getValue().fullName())));
	}

	static void requireVersion(Long requested, long current, String detailKey) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail(detailKey);
		}
	}

}
