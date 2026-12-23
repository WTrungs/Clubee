package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.attendance.dto.AttendancePersonRef;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.club.api.ClubAttendanceSettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PermissionKey;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class SessionGuard {

	private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	private final AccountDirectory accountDirectory;

	private final ClubSettingsQuery clubSettingsQuery;

	ClubAttendanceSettings attendanceSettingsOf(UUID clubId) {
		return clubSettingsQuery.attendanceSettingsOf(clubId);
	}

	MembershipView requireRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	boolean isRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(MembershipView::canAccessClub)
			.orElse(false);
	}

	boolean isActiveMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(view -> view.status() == MemberStatus.ACTIVE || view.status() == MemberStatus.PROBATION)
			.orElse(false);
	}

	boolean isBoardMember(UUID clubId, UUID accountId) {
		return isActiveMember(clubId, accountId) && clubAccess.accessOf(clubId, accountId).canCode("ATT-07");
	}

	List<UUID> expectedAccountIds(Session session, List<SessionRegistration> confirmedRegistrations) {
		List<MembershipView> working = membershipQuery.findWorkingByClub(session.getClubId());
		if (session.getCapacity() != null) {
			Set<UUID> seated = confirmedRegistrations.stream()
				.map(SessionRegistration::getAccountId)
				.collect(Collectors.toSet());
			return working.stream()
				.map(MembershipView::accountId)
				.filter(seated::contains)
				.toList();
		}
		LocalDate sessionDay = session.getStartAt().atZone(VN_ZONE).toLocalDate();
		return working.stream()
			.filter(view -> view.joinedOn() == null || !view.joinedOn().isAfter(sessionDay))
			.map(MembershipView::accountId)
			.toList();
	}

	List<UUID> rosterMemberIds(UUID clubId) {
		return membershipQuery.findRosterByClub(clubId).stream()
			.map(MembershipView::accountId)
			.distinct()
			.toList();
	}

	List<UUID> workingMemberIds(UUID clubId) {
		return membershipQuery.findWorkingByClub(clubId).stream()
			.map(MembershipView::accountId)
			.distinct()
			.toList();
	}

	Collection<UUID> absenceReviewersOf(Session session) {
		return managesSession(session, session.getCreatedBy())
			? List.of(session.getCreatedBy())
			: clubAccess.holdersOf(session.getClubId(), Permission.ATT_03, scopeOf(session));
	}

	String fullNameOf(UUID accountId) {
		AttendancePersonRef person = personRefsOf(Set.of(accountId)).get(accountId);
		return person == null ? "" : person.fullName();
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

	boolean canExportSession(Session session, UUID accountId) {
		return clubAccess.can(session.getClubId(), accountId, Permission.ATT_08, scopeOf(session));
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

	private static AccessScope scopeOf(Session session) {
		return session.getScopeType() == SessionScopeType.DEPARTMENT
			? AccessScope.department(session.getDepartmentId())
			: AccessScope.club();
	}

	static void requireVersion(Long requested, long current, String detailKey) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail(detailKey);
		}
	}

}
