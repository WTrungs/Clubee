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
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.Permission;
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

	private final DepartmentQuery departments;

	private final MemberDepartments memberDepartments;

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

	boolean managesEventAttendance(UUID clubId, UUID accountId) {
		return clubAccess.standingOf(clubId, accountId)
			.filter(standing -> standing.working() && standing.has(Permission.EVT_10))
			.isPresent();
	}

	SessionViewer viewerOf(UUID clubId, UUID accountId) {
		return new SessionViewer(accountId, clubAccess.standingOf(clubId, accountId)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER)));
	}

	List<DepartmentView> departmentsFor(SessionViewer viewer) {
		return departments.findActive(viewer.standing().clubId()).stream()
			.filter(department -> viewer.standing().has(Permission.ATT_01, department.id()))
			.toList();
	}

	Map<UUID, String> departmentNamesOf(UUID clubId) {
		return departments.findAll(clubId).stream().collect(Collectors.toMap(ClubDepartment::id, ClubDepartment::name));
	}

	String departmentNameOf(Session session) {
		return session.getDepartmentId() == null ? null
			: departments.find(session.getClubId(), session.getDepartmentId()).map(DepartmentView::name).orElse(null);
	}

	Map<UUID, String> departmentNamesOf(UUID clubId, Collection<UUID> accountIds) {
		return memberDepartments.namesOf(clubId, accountIds);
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
			.filter(view -> inScope(session, view))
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

	List<UUID> audienceOf(Session session) {
		return membershipQuery.findWorkingByClub(session.getClubId()).stream()
			.filter(view -> inScope(session, view))
			.map(MembershipView::accountId)
			.distinct()
			.toList();
	}

	Collection<UUID> absenceReviewersOf(Session session) {
		return isActiveMember(session.getClubId(), session.getCreatedBy())
			? List.of(session.getCreatedBy())
			: clubAccess.holdersOf(session.getClubId(), Permission.ATT_03, scopeOf(session));
	}

	String fullNameOf(UUID accountId) {
		AttendancePersonRef person = personRefsOf(Set.of(accountId)).get(accountId);
		return person == null ? "" : person.fullName();
	}

	SessionViewer requireManager(Session session, UUID accountId) {
		SessionViewer viewer = viewerOf(session.getClubId(), accountId);
		requireAllowed(viewer.manages(session));
		return viewer;
	}

	SessionViewer require(Permission permission, Session session, UUID accountId) {
		SessionViewer viewer = viewerOf(session.getClubId(), accountId);
		requireAllowed(viewer.can(permission, session));
		return viewer;
	}

	private static void requireAllowed(boolean allowed) {
		if (!allowed) {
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

	private static boolean inScope(Session session, MembershipView member) {
		return session.getDepartmentId() == null || session.getDepartmentId().equals(member.mainDepartmentId());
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
