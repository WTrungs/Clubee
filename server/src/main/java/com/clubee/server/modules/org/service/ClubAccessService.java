package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.PositionView;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ClubAccessService implements ClubAccess {

	private final PositionAssignmentRepository positionRepository;

	private final MembershipQuery membershipQuery;

	private final TermApi termApi;

	private final Clock clock;

	ClubAccessService(PositionAssignmentRepository positionRepository, MembershipQuery membershipQuery,
		TermApi termApi, Clock clock) {
		this.positionRepository = positionRepository;
		this.membershipQuery = membershipQuery;
		this.termApi = termApi;
		this.clock = clock;
	}

	@Override
	@Transactional
	public PositionView assignFounder(UUID clubId, UUID accountId, LocalDate startOn, LocalDate endOn) {
		PositionAssignment position = positionRepository.saveAndFlush(
			PositionAssignment.clubPosition(clubId, accountId, PositionRole.PRESIDENT, startOn, endOn, accountId));
		return new PositionView(position.getId(), position.getClubId(), position.getAccountId(), position.getRole(),
			position.getStartOn(), position.getEndOn());
	}

	@Override
	@Transactional(readOnly = true)
	public AccessView accessOf(UUID clubId, UUID accountId) {
		Set<PositionRole> roles = EnumSet.noneOf(PositionRole.class);
		effectivePositions(clubId, accountId).forEach(position -> roles.add(position.getRole()));
		if (roles.isEmpty()) {
			return AccessView.NONE;
		}
		List<String> titles = roles.stream()
			.filter(PositionRole::isStanding)
			.map(PositionRole::title)
			.toList();
		Set<PermissionKey> permissions = EnumSet.noneOf(PermissionKey.class);
		for (PermissionKey permission : PermissionKey.values()) {
			if (roles.stream().anyMatch(role -> PositionRole.BOARD.contains(role)
				&& DefaultPermissionMatrix.allows(role, permission))) {
				permissions.add(permission);
			}
		}
		return new AccessView(roles, titles, permissions);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean can(UUID clubId, UUID accountId, Permission permission, AccessScope scope) {
		Objects.requireNonNull(scope, "scope");
		return effectivePositions(clubId, accountId).stream()
			.anyMatch(position -> grants(position, permission) && covers(position, scope));
	}

	@Override
	@Transactional(readOnly = true)
	public boolean canAnywhere(UUID clubId, UUID accountId, Permission permission, Set<PositionRole> roles) {
		return effectivePositions(clubId, accountId).stream()
			.anyMatch(position -> roles.contains(position.getRole()) && grants(position, permission));
	}

	@Override
	@Transactional(readOnly = true)
	public Set<Permission> permissionsAt(UUID clubId, UUID accountId, AccessScope scope) {
		Objects.requireNonNull(scope, "scope");
		Set<Permission> permissions = EnumSet.noneOf(Permission.class);
		for (PositionAssignment position : effectivePositions(clubId, accountId)) {
			if (matchesTemplateScope(position) && covers(position, scope)) {
				permissions.addAll(RoleTemplates.of(position.getRole()).permissions());
			}
		}
		return permissions;
	}

	@Override
	@Transactional(readOnly = true)
	public Set<Permission> permissionsAnywhere(UUID clubId, UUID accountId, Set<PositionRole> roles) {
		Set<Permission> permissions = EnumSet.noneOf(Permission.class);
		for (PositionAssignment position : effectivePositions(clubId, accountId)) {
			if (roles.contains(position.getRole()) && matchesTemplateScope(position)) {
				permissions.addAll(RoleTemplates.of(position.getRole()).permissions());
			}
		}
		return permissions;
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> holdersOf(UUID clubId, Permission permission, AccessScope scope) {
		Objects.requireNonNull(scope, "scope");
		List<PositionAssignment> granting = positionRepository.findByClubIdAndRevokedAtIsNull(clubId).stream()
			.filter(position -> grants(position, permission) && covers(position, scope))
			.toList();
		if (granting.isEmpty()) {
			return Set.of();
		}
		Map<UUID, MemberStatus> statuses = membershipQuery.findByStatuses(clubId, EnumSet.of(MemberStatus.ACTIVE,
			MemberStatus.PROBATION)).stream()
			.collect(Collectors.toMap(MembershipView::accountId, MembershipView::status, (first, second) -> first));
		LocalDate today = LocalDate.now(clock);
		Optional<LocalDate> currentTermEnd = termApi.findCurrent(clubId).map(TermView::endOn);
		return granting.stream()
			.filter(position -> statuses.containsKey(position.getAccountId())
				&& eligible(position.getRole(), statuses.get(position.getAccountId()))
				&& inEffect(position, today, currentTermEnd))
			.map(PositionAssignment::getAccountId)
			.collect(Collectors.toUnmodifiableSet());
	}

	private static boolean matchesTemplateScope(PositionAssignment position) {
		return position.getScopeType().name().equals(RoleTemplates.of(position.getRole()).scopeKind().name());
	}

	private static boolean grants(PositionAssignment position, Permission permission) {
		return matchesTemplateScope(position) && RoleTemplates.of(position.getRole()).grants(permission);
	}

	private List<PositionAssignment> effectivePositions(UUID clubId, UUID accountId) {
		List<PositionAssignment> positions = positionRepository.findByClubIdAndAccountIdAndRevokedAtIsNull(clubId,
			accountId);
		if (positions.isEmpty()) {
			return List.of();
		}
		MemberStatus status = membershipQuery.findCurrent(clubId, accountId)
			.map(MembershipView::status)
			.orElse(null);
		if (status == null) {
			return List.of();
		}
		LocalDate today = LocalDate.now(clock);
		Optional<LocalDate> currentTermEnd = termApi.findCurrent(clubId).map(TermView::endOn);
		return positions.stream()
			.filter(position -> eligible(position.getRole(), status) && inEffect(position, today, currentTermEnd))
			.toList();
	}

	private static boolean covers(PositionAssignment position, AccessScope scope) {
		UUID heldScope = position.getScopeId();
		return switch (position.getScopeType()) {
			case CLUB -> true;
			case DEPARTMENT -> scope.kind() == AccessScope.Kind.DEPARTMENT && heldScope.equals(scope.id());
			case EVENT -> (scope.kind() == AccessScope.Kind.EVENT || scope.kind() == AccessScope.Kind.SUBCOMMITTEE)
				&& heldScope.equals(scope.eventId());
			case SUBCOMMITTEE -> scope.kind() == AccessScope.Kind.SUBCOMMITTEE && heldScope.equals(scope.id());
		};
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
