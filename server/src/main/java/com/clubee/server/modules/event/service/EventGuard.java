package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.ClubMembershipSummary;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.event.dto.EventPersonRef;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.ScopedPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.Permission;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class EventGuard {

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	private final AccountDirectory accountDirectory;

	private final ClubSettingsQuery clubSettingsQuery;

	private final ObjectProvider<ClubMembershipSummaryProvider> clubSummaryProvider;

	private final EventStaffRepository staffRepository;
	private final ScopedPermissionQuery permissions;

	ClubActivitySettings activitySettingsOf(UUID clubId) {
		return clubSettingsQuery.activitySettingsOf(clubId);
	}

	boolean isRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(MembershipView::canAccessClub)
			.orElse(false);
	}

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

	boolean hasCurrentMembership(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId).isPresent();
	}

	java.util.Optional<UUID> findActiveUserIdByEmail(String email) {
		return accountDirectory.findActiveUserIdByEmail(email);
	}

	List<MembershipView> workingMembersOf(UUID clubId) {
		return membershipQuery.findWorkingByClub(clubId);
	}

	AccessView accessOf(UUID clubId, UUID accountId) {
		return clubAccess.accessOf(clubId, accountId);
	}

	boolean canCreateEvent(UUID clubId, UUID accountId) {
		return isActiveMember(clubId, accountId) && accessOf(clubId, accountId).can(PermissionKey.CREATE_EVENT);
	}

	boolean canApproveEvent(UUID clubId, UUID accountId) {
		return isActiveMember(clubId, accountId) && accessOf(clubId, accountId).can(PermissionKey.APPROVE_EVENT);
	}

	boolean isEventLead(Event event, UUID accountId) {
		return Objects.equals(event.getLeadAccountId(), accountId) && isActiveMember(event.getClubId(), accountId);
	}

	boolean canRunEvent(Event event, UUID accountId) {
		return can(event, accountId, "EVT-04");
	}

	boolean canManageEventStaff(Event event, UUID accountId) {
		return can(event, accountId, "EVT-08");
	}

	boolean can(Event event, UUID accountId, String code) {
		return canScope(event.getClubId(), accountId, code, "EVENT", event.getId());
	}

	boolean canScope(UUID clubId, UUID accountId, String code, String scopeType, UUID scopeId) {
		var result = permissions.permissionsOf(clubId, accountId, scopeType, scopeId);
		return result.status() == ClubPermissionResult.Status.RESOLVED && result.roleIdsByPermission().containsKey(code);
	}

	boolean canInviteToSubcommittee(Event event, EventSubcommittee sub, UUID accountId) {
		return canScope(event.getClubId(), accountId, "EVT-07", "SUBCOMMITTEE", sub.getId());
	}

	boolean isEventStaff(UUID eventId, UUID accountId) {
		return staffRepository.existsByEventIdAndAccountIdAndLeftAtIsNull(eventId, accountId);
	}

	boolean representsCoHost(UUID coHostClubId, UUID accountId) {
		return canScope(coHostClubId, accountId, "EVT-13", "CLUB", coHostClubId);
	}

	boolean isCurrentStaff(Event event, UUID accountId) {
		boolean member = isRosterMember(event.getClubId(), accountId);
		return staffRepository.findByEventIdAndAccountIdAndLeftAtIsNull(event.getId(), accountId).stream()
			.anyMatch(staff -> member || staff.getKind() != EventStaffKind.MEMBER);
	}

	boolean isOrganizer(Event event, UUID accountId) {
		return can(event, accountId, "MEM-01")
			|| accessOf(event.getClubId(), accountId).canCode("MEM-01")
			|| isEventStaff(event.getId(), accountId);
	}

	boolean managesAttendance(Event event, UUID accountId) {
		return can(event, accountId, "EVT-10") || isEventLead(event, accountId) || isCurrentStaff(event, accountId);
	}

	Set<Permission> permissionsAt(UUID clubId, UUID accountId, AccessScope scope) {
		return clubAccess.permissionsAt(clubId, accountId, scope);
	}

	Map<UUID, EventPersonRef> personRefsOf(Collection<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		return accountDirectory.namesOf(accountIds).entrySet().stream()
			.collect(Collectors.toMap(
				Map.Entry::getKey,
				e -> new EventPersonRef(e.getKey(), e.getValue().fullName())));
	}

	String fullNameOf(UUID accountId) {
		return personRefsOf(List.of(accountId)).getOrDefault(accountId, new EventPersonRef(accountId, "")).fullName();
	}

	String resolveClubName(UUID clubId, UUID accountId) {
		ClubMembershipSummaryProvider provider = clubSummaryProvider.getIfAvailable();
		if (provider == null) {
			return "CLB";
		}
		return provider.membershipsOf(accountId).stream()
			.filter(s -> s.clubId().equals(clubId))
			.map(ClubMembershipSummary::clubName)
			.findFirst()
			.orElse("CLB");
	}

	static void requireVersion(Long requested, long current) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.event.version");
		}
	}

}
