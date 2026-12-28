package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.ClubPermissionResult.Status;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.ScopedPermissionQuery;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ScopedPermissionService implements ScopedPermissionQuery {
	private final ClubPermissionQuery clubPermissions;
	private final MembershipQuery memberships;
	private final TermApi terms;
	private final PositionAssignmentRepository positions;
	private final DepartmentRepository departments;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final EventRoleHolderQuery events;
	private final com.clubee.server.modules.org.api.RecruitmentRoleSource recruitment;
	private final PermissionCatalog catalog;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public ClubPermissionResult permissionsOf(UUID clubId, UUID accountId, String scopeType, UUID scopeId) {
		ScopeType scope;
		try {
			scope = ScopeType.valueOf(scopeType);
		} catch (IllegalArgumentException | NullPointerException error) {
			return empty(Status.INCONSISTENT_DATA);
		}
		if (scopeId == null) return empty(Status.INCONSISTENT_DATA);
		if (scope == ScopeType.CLUB) return clubId.equals(scopeId)
			? clubPermissions.permissionsOf(clubId, accountId) : empty(Status.INCONSISTENT_DATA);
		var base = clubPermissions.permissionsOf(clubId, accountId);
		if (base.status() == Status.INCONSISTENT_DATA) return base;
		Map<String, Set<UUID>> grants = new HashMap<>();
		base.roleIdsByPermission().forEach((code, sources) -> grants.put(code, new HashSet<>(sources)));
		var activeRoles = roles.findByClubIdAndArchivedAtIsNull(clubId);
		Map<UUID, ClubRole> byId = activeRoles.stream().collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		Set<UUID> effective = new HashSet<>();
		if (scope == ScopeType.DEPARTMENT) {
			var current = terms.findCurrent(clubId);
			if (current.isEmpty()) return empty(Status.NO_CURRENT_TERM);
			var term = current.get();
			var department = departments.findByClubIdAndIdIn(clubId, List.of(scopeId)).stream().findFirst();
			if (department.isEmpty() || !term.id().equals(department.get().getTermId())) return empty(Status.INCONSISTENT_DATA);
			if (department.get().getStatus() == DepartmentStatus.CLOSED) return new ClubPermissionResult(Status.RESOLVED, grants);
			var member = memberships.findCurrent(clubId, accountId);
			if (member.isPresent() && member.get().status() == MemberStatus.ACTIVE) {
				for (var position : positions.findByClubIdAndAccountId(clubId, accountId)) {
					if (position.getScopeType() != ScopeType.DEPARTMENT || !scopeId.equals(position.getScopeId())) continue;
					if (position.getTermId() != null && !term.id().equals(position.getTermId())) continue;
					if (!StandingPositionPeriod.consistent(position, term)) return empty(Status.INCONSISTENT_DATA);
					if (!StandingPositionPeriod.effective(position, term, LocalDate.now(clock))) continue;
					var role = byId.get(position.getClubRoleId());
					if (role == null || role.getScopeType() != scope || (role.getTemplateKey() == null
							? position.getRole() != PositionRole.CUSTOM : role.getTemplateKey() != position.getRole())) {
						return empty(Status.INCONSISTENT_DATA);
					}
					if ((position.getRole() == PositionRole.DEPARTMENT_HEAD || position.getRole() == PositionRole.DEPARTMENT_VICE_HEAD)
							&& !scopeId.equals(member.get().mainDepartmentId())) continue;
					effective.add(role.getId());
				}
			}
        } else if (scope == ScopeType.RECRUITMENT) {
            var target = recruitment.findScope(clubId, scopeId);
            if (target.isEmpty()) return empty(Status.INCONSISTENT_DATA);
            if (!target.get().open()) return new ClubPermissionResult(Status.RESOLVED, grants);
            if (memberships.findCurrent(clubId, accountId).map(member -> member.status() == MemberStatus.ACTIVE).orElse(false)
                    && recruitment.assigned(clubId, scopeId, accountId)) {
                for (var position : positions.findByClubIdAndAccountId(clubId, accountId)) {
                    if (!scopeId.equals(position.getScopeId()) || !RecruitmentPositionPeriod.effective(position, LocalDate.now(clock))) continue;
                    var role = byId.get(position.getClubRoleId());
                    if (role == null || role.getTemplateKey() != PositionRole.JUDGE || role.getScopeType() != scope) return empty(Status.INCONSISTENT_DATA);
                    effective.add(role.getId());
                }
            }
		} else {
			var target = events.findScope(clubId, scopeType, scopeId);
			if (target.isEmpty()) return empty(Status.INCONSISTENT_DATA);
			if (!target.get().active()) return new ClubPermissionResult(Status.RESOLVED, grants);
			LocalDate today = LocalDate.now(clock);
			for (var position : positions.findByClubIdAndAccountId(clubId, accountId)) {
				if (position.getRole() != PositionRole.EVENT_CUSTOM || !target.get().eventId().equals(position.getEventId())) continue;
				if (position.getScopeType() == ScopeType.SUBCOMMITTEE && (scope != ScopeType.SUBCOMMITTEE || !scopeId.equals(position.getScopeId()))) continue;
				if (position.getStartOn().isAfter(today) || position.getEndOn() == null || position.getEndOn().isBefore(today)
					|| position.getRevokedOn() != null && position.getRevokedOn().isBefore(today)) continue;
				var role = byId.get(position.getClubRoleId());
				if (role == null || role.getTemplateKey() != null || role.getScopeType() != position.getScopeType()) return empty(Status.INCONSISTENT_DATA);
				if (events.eligibleAccounts(clubId, position.getScopeType().name(), position.getScopeId()).contains(accountId)) effective.add(role.getId());
			}
			for (var holder : events.findByClub(clubId)) {
				if (!accountId.equals(holder.accountId()) || !target.get().eventId().equals(holder.eventId())) continue;
				if (holder.role() == PositionRole.SUBCOMMITTEE_LEAD
						&& (scope != ScopeType.SUBCOMMITTEE || !scopeId.equals(holder.subcommitteeId()))) continue;
				var assignedRole = activeRoles.stream().filter(role -> role.getTemplateKey() == holder.role()).findFirst();
				if (assignedRole.isPresent()) {
					var expected = holder.role() == PositionRole.EVENT_LEAD ? ScopeType.EVENT : ScopeType.SUBCOMMITTEE;
					if (assignedRole.get().getScopeType() != expected) return empty(Status.INCONSISTENT_DATA);
					effective.add(assignedRole.get().getId());
				}
			}
		}
		for (var permission : permissions.findByRoleIdIn(effective)) {
			var role = byId.get(permission.getRoleId());
			var definition = catalog.find(permission.getPermissionCode());
			if (role == null || definition.isEmpty() || !definition.get().scopes().contains(role.getScopeType())) {
				return empty(Status.INCONSISTENT_DATA);
			}
			if (!role.effectiveOn(LocalDate.now(clock))) continue;
			grants.computeIfAbsent(permission.getPermissionCode(), ignored -> new HashSet<>()).add(permission.getRoleId());
		}
		return new ClubPermissionResult(Status.RESOLVED, grants);
	}

	private ClubPermissionResult empty(Status status) {
		return new ClubPermissionResult(status, Map.of());
	}
}
