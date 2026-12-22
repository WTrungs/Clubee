package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.ClubPermissionResult.Status;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import com.clubee.server.modules.term.api.TermStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ClubPermissionService implements ClubPermissionQuery {

	private final MembershipQuery memberships;
	private final TermApi terms;
	private final PositionAssignmentRepository positions;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final PermissionCatalog catalog;
	private final Clock clock;

	ClubPermissionService(MembershipQuery memberships, TermApi terms, PositionAssignmentRepository positions,
		ClubRoleRepository roles, ClubRolePermissionRepository permissions, PermissionCatalog catalog, Clock clock) {
		this.memberships = memberships;
		this.terms = terms;
		this.positions = positions;
		this.roles = roles;
		this.permissions = permissions;
		this.catalog = catalog;
		this.clock = clock;
	}

	@Override
	@Transactional(readOnly = true)
	public ClubPermissionResult permissionsOf(UUID clubId, UUID accountId) {
		if (memberships.findCurrent(clubId, accountId).map(MembershipView::status).orElse(null) != MemberStatus.ACTIVE) {
			return empty(Status.RESOLVED);
		}
		var currentTerm = terms.findCurrent(clubId);
		if (currentTerm.isEmpty()) {
			return empty(Status.NO_CURRENT_TERM);
		}
		TermView term = currentTerm.get();
		LocalDate today = LocalDate.now(clock);
		if (!term.clubId().equals(clubId) || !TermStatus.CURRENT.contains(term.status())
				|| term.startOn().isAfter(today) || !term.endOn().isAfter(term.startOn())) {
			return empty(Status.INCONSISTENT_DATA);
		}
		List<PositionAssignment> candidates = positions.findByClubIdAndAccountId(clubId, accountId).stream()
			.filter(position -> position.getRole().isStanding() && position.getScopeType() == ScopeType.CLUB
				&& !position.getStartOn().isAfter(today))
			.toList();
		if (candidates.isEmpty()) {
			return empty(Status.RESOLVED);
		}
		Set<UUID> roleIds = candidates.stream().map(PositionAssignment::getClubRoleId).collect(Collectors.toSet());
		Map<UUID, ClubRole> byId = roles.findByClubIdAndIdIn(clubId, roleIds).stream()
			.collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		Set<UUID> effectiveRoles = new HashSet<>();
		for (PositionAssignment position : candidates) {
			if (position.getTermId() != null && !term.id().equals(position.getTermId())) continue;
			ClubRole role = byId.get(position.getClubRoleId());
			if (role == null) {
				return empty(Status.INCONSISTENT_DATA);
			}
			if (role.getArchivedAt() != null) {
				continue;
			}
			if (!clubId.equals(position.getScopeId()) || role.getScopeType() != ScopeType.CLUB
				|| (position.getRole() == PositionRole.CUSTOM ? role.getTemplateKey() != null
					: position.getRole() != role.getTemplateKey())) {
				return empty(Status.INCONSISTENT_DATA);
			}
			if (position.getRevokedAt() != null && position.getRevokedOn() == null
					&& position.getEndOn() != null && position.getEndOn().isBefore(today)) continue;
			if (!StandingPositionPeriod.consistent(position, term)) return empty(Status.INCONSISTENT_DATA);
			if (!StandingPositionPeriod.effective(position, term, today)) continue;
			effectiveRoles.add(role.getId());
		}
		if (effectiveRoles.isEmpty()) {
			return empty(Status.RESOLVED);
		}
		Map<String, Set<UUID>> grants = new HashMap<>();
		for (ClubRolePermission permission : permissions.findByRoleIdIn(effectiveRoles)) {
			var definition = catalog.find(permission.getPermissionCode());
			if (definition.isEmpty() || !definition.get().scopes().contains(ScopeType.CLUB)) {
				return empty(Status.INCONSISTENT_DATA);
			}
			grants.computeIfAbsent(permission.getPermissionCode(), ignored -> new HashSet<>()).add(permission.getRoleId());
		}
		return new ClubPermissionResult(Status.RESOLVED, grants);
	}

	private static ClubPermissionResult empty(Status status) {
		return new ClubPermissionResult(status, Map.of());
	}

}
