package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class ClubStandings {

	private final MembershipQuery memberships;

	private final TermApi terms;

	private final PositionAssignmentRepository positions;

	private final ClubRoleRepository roles;

	private final ClubRolePermissionRepository permissions;

	private final ClubPermissionEvaluator evaluator;

	private final Clock clock;

	ClubStandings(MembershipQuery memberships, TermApi terms, PositionAssignmentRepository positions,
		ClubRoleRepository roles, ClubRolePermissionRepository permissions, PermissionCatalog catalog, Clock clock) {
		this.memberships = memberships;
		this.terms = terms;
		this.positions = positions;
		this.roles = roles;
		this.permissions = permissions;
		this.evaluator = new ClubPermissionEvaluator(catalog);
		this.clock = clock;
	}

	List<ClubStanding> of(UUID accountId) {
		List<MembershipView> current = memberships.findCurrentByAccount(accountId).stream()
			.filter(MembershipView::canAccessClub)
			.toList();
		Map<UUID, Set<Permission>> granted = grantedIn(accountId, current.stream()
			.filter(member -> member.status() == MemberStatus.ACTIVE)
			.map(MembershipView::clubId)
			.toList());
		return current.stream()
			.map(member -> new ClubStanding(member.clubId(), member.status(),
				granted.getOrDefault(member.clubId(), Set.of())))
			.toList();
	}

	private Map<UUID, Set<Permission>> grantedIn(UUID accountId, List<UUID> clubIds) {
		if (clubIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<PositionAssignment>> positionsByClub = positions.findByAccountIdAndClubIdIn(accountId, clubIds)
			.stream()
			.collect(Collectors.groupingBy(PositionAssignment::getClubId));
		if (positionsByClub.isEmpty()) {
			return Map.of();
		}
		Preloaded source = preload(positionsByClub);
		Map<UUID, TermView> termByClub = terms.findCurrentIn(positionsByClub.keySet()).stream()
			.collect(Collectors.toMap(TermView::clubId, Function.identity()));
		LocalDate today = LocalDate.now(clock);
		return positionsByClub.keySet().stream()
			.collect(Collectors.toMap(Function.identity(), clubId -> permissionsOf(
				evaluator.evaluate(clubId, termByClub.get(clubId), today, source))));
	}

	private Preloaded preload(Map<UUID, List<PositionAssignment>> positionsByClub) {
		Set<UUID> roleIds = ClubPermissionEvaluator.roleIdsOf(positionsByClub.values().stream()
			.flatMap(List::stream)
			.toList());
		return new Preloaded(positionsByClub,
			roles.findByIdIn(roleIds).stream().collect(Collectors.toMap(ClubRole::getId, Function.identity())),
			permissions.findByRoleIdIn(roleIds).stream()
				.collect(Collectors.groupingBy(ClubRolePermission::getRoleId)));
	}

	private static Set<Permission> permissionsOf(ClubPermissionResult result) {
		return result.status() != ClubPermissionResult.Status.RESOLVED ? Set.of()
			: result.roleIdsByPermission().keySet().stream()
				.map(Permission::fromCode)
				.flatMap(Optional::stream)
				.collect(Collectors.toUnmodifiableSet());
	}

	private record Preloaded(Map<UUID, List<PositionAssignment>> positionsByClub, Map<UUID, ClubRole> roleById,
		Map<UUID, List<ClubRolePermission>> permissionsByRole) implements ClubPermissionEvaluator.Source {

		@Override
		public List<PositionAssignment> positions(UUID clubId) {
			return positionsByClub.getOrDefault(clubId, List.of());
		}

		@Override
		public List<ClubRole> roles(UUID clubId, Set<UUID> roleIds) {
			return roleIds.stream()
				.map(roleById::get)
				.filter(role -> role != null && clubId.equals(role.getClubId()))
				.toList();
		}

		@Override
		public List<ClubRolePermission> permissions(Set<UUID> roleIds) {
			return roleIds.stream()
				.flatMap(roleId -> permissionsByRole.getOrDefault(roleId, List.of()).stream())
				.toList();
		}

	}

}
