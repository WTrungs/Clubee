package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.ClubPermissionResult.Status;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

final class ClubPermissionEvaluator {

	private final PermissionCatalog catalog;

	ClubPermissionEvaluator(PermissionCatalog catalog) {
		this.catalog = catalog;
	}

	interface Source {

		List<PositionAssignment> positions(UUID clubId);

		List<ClubRole> roles(UUID clubId, Set<UUID> roleIds);

		List<ClubRolePermission> permissions(Set<UUID> roleIds);

	}

	ClubPermissionResult evaluate(UUID clubId, TermView term, LocalDate today, Source source) {
		if (term == null) {
			return empty(Status.NO_CURRENT_TERM);
		}
		if (!term.clubId().equals(clubId) || !TermStatus.CURRENT.contains(term.status())
				|| term.startOn().isAfter(today) || !term.endOn().isAfter(term.startOn())) {
			return empty(Status.INCONSISTENT_DATA);
		}
		List<PositionAssignment> candidates = source.positions(clubId).stream()
			.filter(position -> position.getRole().isStanding() && position.getScopeType() == ScopeType.CLUB
				&& !position.getStartOn().isAfter(today))
			.toList();
		if (candidates.isEmpty()) {
			return empty(Status.RESOLVED);
		}
		Map<UUID, ClubRole> byId = source.roles(clubId, roleIdsOf(candidates)).stream()
			.collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		Set<UUID> effectiveRoles = new HashSet<>();
		for (PositionAssignment position : candidates) {
			if (position.getTermId() != null && !term.id().equals(position.getTermId())) continue;
			ClubRole role = byId.get(position.getClubRoleId());
			if (role == null) {
				return empty(Status.INCONSISTENT_DATA);
			}
			if (!role.effectiveOn(today)) {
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
		for (ClubRolePermission permission : source.permissions(effectiveRoles)) {
			var definition = catalog.find(permission.getPermissionCode());
			if (definition.isEmpty() || !definition.get().scopes().contains(ScopeType.CLUB)) {
				return empty(Status.INCONSISTENT_DATA);
			}
			grants.computeIfAbsent(permission.getPermissionCode(), ignored -> new HashSet<>()).add(permission.getRoleId());
		}
		return new ClubPermissionResult(Status.RESOLVED, grants);
	}

	static Set<UUID> roleIdsOf(Collection<PositionAssignment> positions) {
		return positions.stream().map(PositionAssignment::getClubRoleId).collect(Collectors.toSet());
	}

	static ClubPermissionResult empty(Status status) {
		return new ClubPermissionResult(status, Map.of());
	}

}
