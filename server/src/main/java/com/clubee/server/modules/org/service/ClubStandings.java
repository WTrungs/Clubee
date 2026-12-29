package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.DepartmentRepository;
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

	private final DepartmentRepository departments;

	private final PermissionCatalog catalog;

	private final ClubPermissionEvaluator evaluator;

	private final Clock clock;

	ClubStandings(MembershipQuery memberships, TermApi terms, PositionAssignmentRepository positions,
		ClubRoleRepository roles, ClubRolePermissionRepository permissions, DepartmentRepository departments,
		PermissionCatalog catalog, Clock clock) {
		this.memberships = memberships;
		this.terms = terms;
		this.positions = positions;
		this.roles = roles;
		this.permissions = permissions;
		this.departments = departments;
		this.catalog = catalog;
		this.evaluator = new ClubPermissionEvaluator(catalog);
		this.clock = clock;
	}

	List<ClubStanding> of(UUID accountId) {
		return standingsOf(accountId, memberships.findCurrentByAccount(accountId).stream()
			.filter(MembershipView::canAccessClub)
			.toList());
	}

	Optional<ClubStanding> of(UUID clubId, UUID accountId) {
		return memberships.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.map(member -> standingsOf(accountId, List.of(member)).getFirst());
	}

	private List<ClubStanding> standingsOf(UUID accountId, List<MembershipView> current) {
		Map<UUID, Granted> granted = grantedIn(accountId, current.stream()
			.filter(member -> member.status() == MemberStatus.ACTIVE)
			.collect(Collectors.toMap(MembershipView::clubId, Function.identity())));
		return current.stream()
			.map(member -> {
				Granted grants = granted.getOrDefault(member.clubId(), Granted.NONE);
				return new ClubStanding(member.clubId(), member.status(), grants.club(), grants.departments(),
					member.mainDepartmentId());
			})
			.toList();
	}

	private Map<UUID, Granted> grantedIn(UUID accountId, Map<UUID, MembershipView> activeByClub) {
		if (activeByClub.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<PositionAssignment>> positionsByClub = positions
			.findByAccountIdAndClubIdIn(accountId, activeByClub.keySet())
			.stream()
			.collect(Collectors.groupingBy(PositionAssignment::getClubId));
		if (positionsByClub.isEmpty()) {
			return Map.of();
		}
		Preloaded source = preload(positionsByClub);
		Map<UUID, TermView> termByClub = terms.findCurrentIn(positionsByClub.keySet()).stream()
			.collect(Collectors.toMap(TermView::clubId, Function.identity()));
		Map<UUID, List<Department>> departmentsByClub = departmentsOf(positionsByClub);
		LocalDate today = LocalDate.now(clock);
		return positionsByClub.keySet().stream()
			.collect(Collectors.toMap(Function.identity(), clubId -> {
				TermView term = termByClub.get(clubId);
				ClubPermissionResult club = evaluator.evaluate(clubId, term, today, source);
				if (club.status() != ClubPermissionResult.Status.RESOLVED) {
					return Granted.NONE;
				}
				Map<UUID, Set<Permission>> byDepartment = departmentsByClub.getOrDefault(clubId, List.of()).stream()
					.filter(department -> department.getStatus() == DepartmentStatus.ACTIVE
						&& term.id().equals(department.getTermId()))
					.collect(Collectors.toMap(Department::getId, department -> departmentPermissions(department.getId(),
						activeByClub.get(clubId).mainDepartmentId(), positionsByClub.get(clubId), term, source, today)));
				return new Granted(permissionsOf(club.roleIdsByPermission().keySet()), byDepartment);
			}));
	}

	private Map<UUID, List<Department>> departmentsOf(Map<UUID, List<PositionAssignment>> positionsByClub) {
		Set<UUID> ids = positionsByClub.values().stream()
			.flatMap(List::stream)
			.filter(position -> position.getScopeType() == ScopeType.DEPARTMENT)
			.map(PositionAssignment::getScopeId)
			.collect(Collectors.toSet());
		return ids.isEmpty() ? Map.of() : departments.findByClubIdInAndIdIn(positionsByClub.keySet(), ids).stream()
			.collect(Collectors.groupingBy(Department::getClubId));
	}

	private Set<Permission> departmentPermissions(UUID departmentId, UUID mainDepartmentId,
		List<PositionAssignment> held, TermView term, Preloaded source, LocalDate today) {
		Set<UUID> roleIds = DepartmentRoles.effective(departmentId, mainDepartmentId, held, term,
			source.activeRoles(term.clubId()), today).orElse(Set.of()).stream()
			.filter(roleId -> source.roleById().get(roleId).effectiveOn(today))
			.collect(Collectors.toSet());
		Set<String> codes = source.permissions(roleIds).stream()
			.map(ClubRolePermission::getPermissionCode)
			.collect(Collectors.toSet());
		boolean allowed = codes.stream().allMatch(code -> catalog.find(code)
			.filter(definition -> definition.scopes().contains(ScopeType.DEPARTMENT))
			.isPresent());
		return allowed ? permissionsOf(codes) : Set.of();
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

	private static Set<Permission> permissionsOf(Set<String> codes) {
		return codes.stream()
			.map(Permission::fromCode)
			.flatMap(Optional::stream)
			.collect(Collectors.toUnmodifiableSet());
	}

	private record Granted(Set<Permission> club, Map<UUID, Set<Permission>> departments) {

		private static final Granted NONE = new Granted(Set.of(), Map.of());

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

		Map<UUID, ClubRole> activeRoles(UUID clubId) {
			return roleById.values().stream()
				.filter(role -> clubId.equals(role.getClubId()) && role.getArchivedAt() == null)
				.collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		}

		@Override
		public List<ClubRolePermission> permissions(Set<UUID> roleIds) {
			return roleIds.stream()
				.flatMap(roleId -> permissionsByRole.getOrDefault(roleId, List.of()).stream())
				.toList();
		}

	}

}
