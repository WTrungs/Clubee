package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.StandingPosition;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class StandingPositionsService implements StandingPositions {

	private static final Comparator<PositionAssignment> ORDER = Comparator.comparing(PositionAssignment::getRole)
		.thenComparing(PositionAssignment::getStartOn)
		.thenComparing(PositionAssignment::getId);

	private final PositionAssignmentRepository positions;

	private final ClubRoleRepository roles;

	private final DepartmentRepository departments;

	private final MembershipQuery memberships;

	private final TermApi terms;

	private final ClubPermissionQuery permissions;

	private final RoleHolderService holders;

	private final Clock clock;

	@Override
	public List<StandingPosition> findOpen(UUID clubId) {
		LocalDate today = LocalDate.now(clock);
		Map<UUID, TermView> termsById = terms.listByClub(clubId).stream()
			.collect(Collectors.toMap(TermView::id, Function.identity()));
		List<PositionAssignment> open = positions.findByClubId(clubId).stream()
			.filter(position -> position.getRole().isStanding())
			.filter(position -> StandingPositionPeriod.open(position, termsById.get(position.getTermId()), today))
			.sorted(ORDER)
			.toList();
		if (open.isEmpty()) {
			return List.of();
		}
		Map<UUID, ClubRole> rolesById = roles
			.findByClubIdAndIdIn(clubId, open.stream().map(PositionAssignment::getClubRoleId).distinct().toList())
			.stream()
			.collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		Map<UUID, Department> departmentsById = departments.findByClubId(clubId).stream()
			.collect(Collectors.toMap(Department::getId, Function.identity()));
		Map<UUID, MembershipView> members = memberships.findActiveByClub(clubId).stream()
			.collect(Collectors.toMap(MembershipView::accountId, Function.identity()));
		return open.stream().map(position -> {
			Department department = position.getScopeType() == ScopeType.DEPARTMENT
				? departmentsById.get(position.getScopeId()) : null;
			return new StandingPosition(position.getId(), position.getAccountId(), position.getRole(),
				title(position, rolesById.get(position.getClubRoleId()), department),
				position.getScopeType() == ScopeType.DEPARTMENT ? position.getScopeId() : null, position.getStartOn(),
				effective(position, termsById.get(position.getTermId()), members.get(position.getAccountId()),
					department, today));
		}).toList();
	}

	@Override
	public OptionalInt authorityOf(UUID clubId, UUID accountId, Permission permission) {
		ClubPermissionResult granted = permissions.permissionsOf(clubId, accountId);
		Set<UUID> sources = granted.roleIdsByPermission().getOrDefault(permission.code(), Set.of());
		if (granted.status() != ClubPermissionResult.Status.RESOLVED || sources.isEmpty()) {
			return OptionalInt.empty();
		}
		return roles.findByClubIdAndIdInAndArchivedAtIsNull(clubId, sources).stream()
			.mapToInt(ClubRole::getLevel)
			.min();
	}

	@Override
	public OptionalInt levelOf(UUID clubId, UUID accountId) {
		List<ClubRole> active = roles.findByClubIdAndArchivedAtIsNull(clubId);
		Map<UUID, Set<UUID>> listed = holders.find(clubId, active).listed();
		return active.stream()
			.filter(role -> listed.getOrDefault(role.getId(), Set.of()).contains(accountId))
			.mapToInt(ClubRole::getLevel)
			.min();
	}

	@Override
	public boolean assignable(UUID clubId) {
		return terms.findCurrent(clubId)
			.filter(term -> StandingPositionPeriod.assignable(term, LocalDate.now(clock)))
			.isPresent();
	}

	@Override
	public Optional<LocalDate> firstStartOf(UUID clubId, UUID accountId, LocalDate since, Set<UUID> ignoredScopeIds) {
		return positions.findByClubIdAndAccountId(clubId, accountId).stream()
			.filter(position -> !ignoredScopeIds.contains(position.getScopeId()))
			.filter(position -> since == null || !position.getStartOn().isBefore(since))
			.filter(position -> !StandingPositionPeriod.cancelled(position))
			.map(PositionAssignment::getStartOn)
			.min(Comparator.naturalOrder());
	}

	private static String title(PositionAssignment position, ClubRole role, Department department) {
		String name = role == null ? position.getRole().title() : role.getName();
		return department == null ? name : name + " " + department.getName();
	}

	private static boolean effective(PositionAssignment position, TermView term, MembershipView member,
		Department department, LocalDate today) {
		if (term == null || member == null || member.status() != MemberStatus.ACTIVE
			|| !StandingPositionPeriod.effective(position, term, today)) {
			return false;
		}
		if (position.getScopeType() != ScopeType.DEPARTMENT) {
			return true;
		}
		boolean leads = position.getRole() == PositionRole.DEPARTMENT_HEAD
			|| position.getRole() == PositionRole.DEPARTMENT_VICE_HEAD;
		return department != null && department.getStatus() == DepartmentStatus.ACTIVE
			&& term.id().equals(department.getTermId())
			&& (!leads || department.getId().equals(member.mainDepartmentId()));
	}

}
