package com.clubee.server.modules.org.service;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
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
	private final ClubPermissionQuery permissionQuery;
	private final PositionSnapshots snapshots;
	private final PositionJournal journal;
	private final com.clubee.server.modules.org.api.ScopedPermissionQuery scoped;
	private final RoleHolderService holders;
	private final com.clubee.server.modules.org.repository.ClubRolePermissionRepository rolePermissions;
	private final com.clubee.server.modules.org.api.EventRoleHolderQuery eventHolders;
	private final ClubStandings standings;

	ClubAccessService(PositionAssignmentRepository positionRepository, MembershipQuery membershipQuery,
		TermApi termApi, Clock clock, RoleProvisioningService roleProvisioning, ClubRoleRepository clubRoles,
		ClubMutationLock clubMutationLock, ClubPermissionQuery permissionQuery, PositionSnapshots snapshots, PositionJournal journal,
		com.clubee.server.modules.org.api.ScopedPermissionQuery scoped, RoleHolderService holders,
		com.clubee.server.modules.org.repository.ClubRolePermissionRepository rolePermissions,
		com.clubee.server.modules.org.api.EventRoleHolderQuery eventHolders, ClubStandings standings) {
		this.positionRepository = positionRepository;
		this.membershipQuery = membershipQuery;
		this.termApi = termApi;
		this.clock = clock;
		this.roleProvisioning = roleProvisioning;
		this.clubRoles = clubRoles;
		this.clubMutationLock = clubMutationLock;
		this.permissionQuery = permissionQuery;
		this.snapshots = snapshots;
		this.journal = journal;
		this.scoped = scoped;
		this.holders = holders;
		this.rolePermissions = rolePermissions;
		this.eventHolders = eventHolders;
		this.standings = standings;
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
		var definition = clubRoles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, PositionRole.PRESIDENT)
			.orElseThrow(() -> new IllegalStateException("Missing president role"));
		UUID roleId = definition.getId();
		PositionAssignment position = PositionAssignment.clubPosition(clubId, accountId, PositionRole.PRESIDENT,
			startOn, endOn, accountId, roleId);
		termApi.findCurrent(clubId).ifPresent(term -> position.bindTerm(term.id()));
		snapshots.capture(position, definition);
		positionRepository.saveAndFlush(position);
		journal.founder(position, definition);
		return new PositionView(position.getId(), position.getClubId(), position.getAccountId(), position.getRole(),
			position.getStartOn(), position.getEndOn());
	}

	@Override
	@Transactional(readOnly = true)
	public AccessView accessOf(UUID clubId, UUID accountId) {
		List<PositionAssignment> positions = positionRepository.findByClubIdAndAccountId(clubId,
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
		Optional<TermView> currentTerm = termApi.findCurrent(clubId);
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
		Map<UUID, ClubRole> activeRoles = clubRoles.findByClubIdAndArchivedAtIsNull(clubId).stream()
			.collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		for (PositionAssignment position : positions) {
			ClubRole definition = activeRoles.get(position.getClubRoleId());
			if (definition == null || !definition.effectiveOn(today)) {
				continue;
			}
			if (status == MemberStatus.ACTIVE && RecruitmentPositionPeriod.effective(position, today)) {
				roles.add(PositionRole.JUDGE);
			}
			if (eligible(position.getRole(), status) && inEffect(position, today, currentTerm)) {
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
		var granted = permissionQuery.permissionsOf(clubId, accountId);
		if (granted.status() == ClubPermissionResult.Status.INCONSISTENT_DATA) return AccessView.NONE;
		for (PermissionKey permission : PermissionKey.values()) {
			if (permission.codes().stream().anyMatch(granted.roleIdsByPermission()::containsKey)) {
				permissions.add(permission);
			}
		}
		return new AccessView(roles, titles, permissions, granted.roleIdsByPermission().keySet());
	}

	@Override
	@Transactional(readOnly = true)
	public List<ClubStanding> standingsOf(UUID accountId) {
		return standings.of(accountId);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<ClubStanding> standingOf(UUID clubId, UUID accountId) {
		return standings.of(clubId, accountId);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean can(UUID clubId, UUID accountId, Permission permission, AccessScope scope) {
		return permissionsAt(clubId, accountId, scope).contains(permission);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean canAnywhere(UUID clubId, UUID accountId, Permission permission, Set<PositionRole> roles) {
		return permissionsAnywhere(clubId, accountId, roles).contains(permission);
	}

	@Override
	@Transactional(readOnly = true)
	public Set<Permission> permissionsAt(UUID clubId, UUID accountId, AccessScope scope) {
		Objects.requireNonNull(scope, "scope");
		UUID scopeId = scope.kind() == AccessScope.Kind.CLUB ? clubId : scope.id();
		var result = scoped.permissionsOf(clubId, accountId, scope.kind().name(), scopeId);
		if (result.status() != ClubPermissionResult.Status.RESOLVED) return Set.of();
		return result.roleIdsByPermission().keySet().stream().map(Permission::fromCode)
			.flatMap(Optional::stream).collect(Collectors.toUnmodifiableSet());
	}

	@Override
	@Transactional(readOnly = true)
	public Set<Permission> permissionsAnywhere(UUID clubId, UUID accountId, Set<PositionRole> kinds) {
		var roles = clubRoles.findByClubIdAndArchivedAtIsNull(clubId);
		var effective = holders.find(clubId, roles).effective();
		var ids = roles.stream().filter(role -> kinds.contains(role.getTemplateKey() == null ? PositionRole.CUSTOM : role.getTemplateKey()))
			.filter(role -> effective.getOrDefault(role.getId(), Set.of()).contains(accountId)).map(ClubRole::getId).toList();
		return rolePermissions.findByRoleIdIn(ids).stream().map(item -> Permission.fromCode(item.getPermissionCode()))
			.flatMap(Optional::stream).collect(Collectors.toUnmodifiableSet());
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> holdersOf(UUID clubId, Permission permission, AccessScope scope) {
		Set<UUID> candidates = new HashSet<>();
		membershipQuery.findWorkingByClub(clubId).forEach(member -> candidates.add(member.accountId()));
		eventHolders.findByClub(clubId).forEach(holder -> candidates.add(holder.accountId()));
		return candidates.stream().filter(accountId -> can(clubId, accountId, permission, scope)).collect(Collectors.toUnmodifiableSet());
	}
	private static boolean eligible(PositionRole role, MemberStatus status) {
		if (role.isStanding()) {
			return status == MemberStatus.ACTIVE;
		}
		return status == MemberStatus.ACTIVE || status == MemberStatus.PROBATION;
	}

	private static boolean inEffect(PositionAssignment position, LocalDate today, Optional<TermView> currentTerm) {
		return position.getRole().isStanding() && currentTerm
			.filter(term -> StandingPositionPeriod.effective(position, term, today)).isPresent();
	}

}
