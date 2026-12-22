package com.clubee.server.modules.org.service;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.PositionView;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ClubAccessService implements ClubAccess {

	private final PositionAssignmentRepository positionRepository;

	private final MembershipQuery membershipQuery;

	private final TermApi termApi;

	private final Clock clock;

	private final RoleProvisioningService roleProvisioning;

	private final ClubRoleRepository clubRoles;

	private final ClubMutationLock clubMutationLock;

	ClubAccessService(PositionAssignmentRepository positionRepository, MembershipQuery membershipQuery,
		TermApi termApi, Clock clock, RoleProvisioningService roleProvisioning, ClubRoleRepository clubRoles,
		ClubMutationLock clubMutationLock) {
		this.positionRepository = positionRepository;
		this.membershipQuery = membershipQuery;
		this.termApi = termApi;
		this.clock = clock;
		this.roleProvisioning = roleProvisioning;
		this.clubRoles = clubRoles;
		this.clubMutationLock = clubMutationLock;
	}

	@Override
	@Transactional
	public void initializeRoles(UUID clubId) {
		clubMutationLock.acquire(clubId);
		roleProvisioning.initialize(clubId);
	}

	@Override
	@Transactional
	public PositionView assignFounder(UUID clubId, UUID accountId, LocalDate startOn, LocalDate endOn) {
		clubMutationLock.acquire(clubId);
		UUID roleId = clubRoles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, PositionRole.PRESIDENT)
			.orElseThrow(() -> new IllegalStateException("Missing president role"))
			.getId();
		PositionAssignment position = PositionAssignment.clubPosition(clubId, accountId, PositionRole.PRESIDENT,
			startOn, endOn, accountId, roleId);
		termApi.findCurrent(clubId).ifPresent(term -> position.bindTerm(term.id()));
		positionRepository.saveAndFlush(position);
		return new PositionView(position.getId(), position.getClubId(), position.getAccountId(), position.getRole(),
			position.getStartOn(), position.getEndOn());
	}

	@Override
	@Transactional(readOnly = true)
	public AccessView accessOf(UUID clubId, UUID accountId) {
		List<PositionAssignment> positions = positionRepository.findByClubIdAndAccountIdAndRevokedAtIsNull(clubId,
			accountId);
		if (positions.isEmpty()) {
			return AccessView.NONE;
		}
		MemberStatus status = membershipQuery.findCurrent(clubId, accountId)
			.map(MembershipView::status)
			.orElse(null);
		if (status == null) {
			return AccessView.NONE;
		}
		LocalDate today = LocalDate.now(clock);
		Optional<LocalDate> currentTermEnd = termApi.findCurrent(clubId).map(TermView::endOn);
		List<UUID> customRoleIds = positions.stream().filter(position -> position.getRole() == PositionRole.CUSTOM)
			.map(PositionAssignment::getClubRoleId).distinct().toList();
		Map<UUID, String> customNames = new HashMap<>();
		if (!customRoleIds.isEmpty()) {
			for (ClubRole role : clubRoles.findByClubIdAndIdInAndArchivedAtIsNull(clubId, customRoleIds)) {
				if (role.getTemplateKey() == null) {
					customNames.put(role.getId(), role.getName());
				}
			}
		}
		Set<PositionRole> roles = EnumSet.noneOf(PositionRole.class);
		Set<String> customTitles = new HashSet<>();
		for (PositionAssignment position : positions) {
			if (eligible(position.getRole(), status) && inEffect(position, today, currentTermEnd)) {
				if (position.getRole() == PositionRole.CUSTOM) {
					String name = customNames.get(position.getClubRoleId());
					if (name == null) {
						continue;
					}
					customTitles.add(name);
				}
				roles.add(position.getRole());
			}
		}
		if (roles.isEmpty()) {
			return AccessView.NONE;
		}
		List<String> titles = new ArrayList<>(roles.stream()
			.filter(role -> role.isStanding() && role != PositionRole.CUSTOM)
			.map(PositionRole::title)
			.toList());
		customTitles.stream().sorted().forEach(titles::add);
		Set<PermissionKey> permissions = EnumSet.noneOf(PermissionKey.class);
		for (PermissionKey permission : PermissionKey.values()) {
			if (roles.stream().anyMatch(role -> PositionRole.BOARD.contains(role)
				&& DefaultPermissionMatrix.allows(role, permission))) {
				permissions.add(permission);
			}
		}
		return new AccessView(roles, titles, permissions);
	}

	private static boolean eligible(PositionRole role, MemberStatus status) {
		if (role.isStanding()) {
			return status == MemberStatus.ACTIVE;
		}
		return status == MemberStatus.ACTIVE || status == MemberStatus.PROBATION;
	}

	private static boolean inEffect(PositionAssignment position, LocalDate today, Optional<LocalDate> currentTermEnd) {
		if (position.getStartOn().isAfter(today)) {
			return false;
		}
		LocalDate endOn = position.getEndOn();
		if (endOn == null || !today.isAfter(endOn)) {
			return true;
		}
		return position.getRole().isStanding() && currentTermEnd.filter(endOn::equals).isPresent();
	}

}
