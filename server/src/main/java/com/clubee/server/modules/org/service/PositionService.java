package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.ScopedPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.dto.AssignableRoleResponse;
import com.clubee.server.modules.org.dto.CreatePositionRequest;
import com.clubee.server.modules.org.dto.PositionCandidateResponse;
import com.clubee.server.modules.org.dto.PositionResponse;
import com.clubee.server.modules.org.dto.RevokePositionRequest;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PositionService {
	private final OrgMutationAccess access;
	private final PermissionAuthority authority;
	private final ScopedPermissionQuery scopedPermissions;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final PositionAssignmentRepository positions;
	private final DepartmentRepository departments;
	private final MembershipQuery memberships;
	private final AccountDirectory accounts;
	private final TermApi terms;
	private final PositionQueryService queries;
	private final PositionSnapshots snapshots;
	private final PositionJournal journal;
	private final GovernanceContinuity governance;
	private final Validator validator;
	private final Clock clock;
	private final com.clubee.server.modules.org.api.EventRoleHolderQuery eventScopes;

	@Transactional
	public PositionResponse assign(UUID clubId, UUID actorId, CreatePositionRequest request) {
		if ("EVENT_CUSTOM".equals(request.role())) return assignEvent(clubId, actorId, request);
		access.require(clubId, actorId, "ORG-11");
		var role = target(clubId, request.role(), request.roleId());
		authority.requireLower(role.getLevel(), authority.require(clubId, actorId, "ORG-11", "CLUB", clubId));
		var term = running(clubId);
		var violations = validator.validate(request);
		if (!violations.isEmpty()) throw new ConstraintViolationException(violations);
		validateScope(clubId, role, request.scopeId(), term);
		if (request.startOn().isBefore(term.startOn()) || request.startOn().isAfter(term.endOn())
				|| request.endOn().isBefore(request.startOn()) || request.endOn().isAfter(term.endOn())) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("startOn", "validation.position.dates");
		}
		var member = memberships.findCurrent(clubId, request.userId()).orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION).withFieldError("userId", "validation.position.person"));
		if (!eligible(member, role, request.scopeId())) throw new BusinessException(ErrorCode.VALIDATION).withFieldError("userId", "validation.position.person");
		for (var position : positions.findByClubIdAndAccountId(clubId, request.userId())) {
			if (!role.getId().equals(position.getClubRoleId()) || !request.scopeId().equals(position.getScopeId()) || !term.id().equals(position.getTermId())) continue;
			LocalDate last = position.getRevokedOn() == null ? position.getEndOn() : position.getRevokedOn();
			if (last == null) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
			if (!last.isBefore(position.getStartOn()) && !last.isBefore(request.startOn()) && !request.endOn().isBefore(position.getStartOn())) throw new BusinessException(ErrorCode.ALREADY_HOLDS);
		}
		var granted = scopedPermissions.permissionsOf(clubId, actorId, role.getScopeType().name(), request.scopeId());
		var requested = permissions.findByRoleIdIn(List.of(role.getId())).stream().map(ClubRolePermission::getPermissionCode).toList();
		if (granted.status() != ClubPermissionResult.Status.RESOLVED || !granted.roleIdsByPermission().keySet().containsAll(requested)) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("roleId", "validation.role.permissions");
		}
		var position = PositionAssignment.assigned(clubId, request.userId(), role, request.scopeId(), request.startOn(), request.endOn(), actorId, term.id(), null);
		snapshots.capture(position, role);
		positions.saveAndFlush(position);
		var response = queries.response(position, actorId, false);
		journal.record(position, actorId, "GRANT_ROLE", request.startOn(), null, response, null);
		journal.notifyChange(position, actorId, "GRANT_ROLE", request.startOn(), response);
		return response;
	}

	@Transactional
	public PositionResponse revoke(UUID clubId, UUID actorId, UUID positionId, RevokePositionRequest request) {
		access.scoped(clubId, actorId);
		var position = positions.findByIdAndClubId(positionId, clubId).orElseThrow(() -> new BusinessException(ErrorCode.POSITION_NOT_FOUND));
		if (position.getRole() == PositionRole.EVENT_CUSTOM) {
			authority.require(clubId, actorId, "ORG-12", position.getScopeType().name(), position.getScopeId());
		} else {
			access.require(clubId, actorId, "ORG-12");
			if (!position.getRole().isStanding()) throw new BusinessException(ErrorCode.EVENT_POSITION);
		}
		OrgMutationAccess.version(request.version(), position.getVersion());
		if (position.getRevokedAt() != null || "ENDED".equals(queries.lifecycleStatus(position))) throw new BusinessException(ErrorCode.INVALID_TRANSITION);
		if (!queries.canRevoke(position, actorId)) throw new BusinessException(ErrorCode.LEVEL_TOO_HIGH);
		var violations = validator.validate(request);
		if (!violations.isEmpty()) throw new ConstraintViolationException(violations);
		LocalDate today = LocalDate.now(clock);
		if (request.handoverOn().isBefore(today) || request.handoverOn().isAfter(position.getEndOn())) throw new BusinessException(ErrorCode.VALIDATION).withFieldError("handoverOn", "validation.position.dates");
		if (position.getAssignmentSnapshot() == null) {
			var role = roles.findByClubIdAndIdIn(clubId, List.of(position.getClubRoleId())).stream().findFirst().orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
			snapshots.capture(position, role);
		}
		var before = queries.response(position, actorId, false);
		LocalDate last = request.handoverOn().isAfter(position.getStartOn()) ? request.handoverOn().minusDays(1) : position.getStartOn().minusDays(1);
		position.revoke(last, Instant.now(clock), request.reason());
		positions.saveAndFlush(position);
		try { if (position.getRole().isStanding()) governance.require(clubId); } catch (BusinessException error) {
			if (error.getErrorCode() == ErrorCode.LAST_ROLE_ADMIN) throw new BusinessException(ErrorCode.LAST_PRESIDENT);
			throw error;
		}
		var after = queries.response(position, actorId, false);
		journal.record(position, actorId, "REVOKE_ROLE", request.handoverOn(), before, after, request.reason());
		journal.notifyChange(position, actorId, "REVOKE_ROLE", request.handoverOn(), after);
		return after;
	}

	@Transactional(readOnly = true)
	public List<AssignableRoleResponse> assignable(UUID clubId, UUID actorId) {
		if (!memberships.findCurrent(clubId, actorId).map(member -> member.canAccessClub()).orElse(false)) throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		var result = new java.util.ArrayList<AssignableRoleResponse>();
		for (var role : roles.findByClubIdAndArchivedAtIsNull(clubId)) {
			if (role.getScopeType() == ScopeType.RECRUITMENT) continue;
			boolean event = role.getScopeType() == ScopeType.EVENT || role.getScopeType() == ScopeType.SUBCOMMITTEE;
			if (event) {
				if (role.getTemplateKey() != null) continue;
				var scopes = eventScopes.scopes(clubId, role.getScopeType().name()).stream().filter(scope -> assignableAt(clubId, actorId, role, scope.scopeId())).toList();
				if (!scopes.isEmpty()) result.add(new AssignableRoleResponse(role.getId(), PositionRole.EVENT_CUSTOM, role.getName(), role.getColor(), role.getLevel(), role.getScopeType(), scopes));
			} else {
				try {
					int level = authority.require(clubId, actorId, "ORG-11", "CLUB", clubId);
					if (role.getLevel() > level) result.add(new AssignableRoleResponse(role.getId(), role.getTemplateKey() == null ? PositionRole.CUSTOM : role.getTemplateKey(), role.getName(), role.getColor(), role.getLevel(), role.getScopeType()));
				} catch (BusinessException error) {
					if (error.getErrorCode() != ErrorCode.FORBIDDEN) throw error;
				}
			}
		}
		result.sort(Comparator.comparingInt(AssignableRoleResponse::level).thenComparing(AssignableRoleResponse::name));
		if (result.isEmpty()) access.read(clubId, actorId, "ORG-11");
		return List.copyOf(result);
	}

	private boolean assignableAt(UUID clubId, UUID actorId, ClubRole role, UUID scopeId) {
		try {
			authority.requireLower(role.getLevel(), authority.require(clubId, actorId, "ORG-11", role.getScopeType().name(), scopeId));
			var granted = scopedPermissions.permissionsOf(clubId, actorId, role.getScopeType().name(), scopeId);
			return granted.status() == ClubPermissionResult.Status.RESOLVED && granted.roleIdsByPermission().keySet().containsAll(
				permissions.findByRoleIdIn(List.of(role.getId())).stream().map(ClubRolePermission::getPermissionCode).toList());
		} catch (BusinessException error) {
			if (error.getErrorCode() != ErrorCode.FORBIDDEN && error.getErrorCode() != ErrorCode.LEVEL_TOO_HIGH) throw error;
			return false;
		}
	}

	@Transactional(readOnly = true)
	public List<PositionCandidateResponse> candidates(UUID clubId, UUID actorId, String kind, UUID roleId, UUID scopeId) {
		if ("EVENT_CUSTOM".equals(kind)) {
			access.scoped(clubId, actorId);
			var role = target(clubId, kind, roleId);
			authority.requireLower(role.getLevel(), authority.require(clubId, actorId, "ORG-11", role.getScopeType().name(), scopeId));
			var eligible = eventScopes.eligibleAccounts(clubId, role.getScopeType().name(), scopeId);
			var held = positions.findByClubId(clubId).stream().filter(position -> role.getId().equals(position.getClubRoleId())
				&& scopeId.equals(position.getScopeId()) && !"ENDED".equals(queries.lifecycleStatus(position)))
				.map(PositionAssignment::getAccountId).collect(java.util.stream.Collectors.toSet());
			var names = accounts.namesOf(eligible);
			return eligible.stream().filter(id -> !held.contains(id)).map(id -> new PositionCandidateResponse(id,
				names.containsKey(id) ? names.get(id).fullName() : "Không xác định tên", null))
				.sorted(Comparator.comparing(PositionCandidateResponse::fullName)).toList();
		}
		access.read(clubId, actorId, "ORG-11");
		var role = target(clubId, kind, roleId);
		authority.requireLower(role.getLevel(), authority.require(clubId, actorId, "ORG-11", "CLUB", clubId));
		var term = terms.findCurrent(clubId).orElseThrow(() -> new BusinessException(ErrorCode.NO_RUNNING_TERM));
		validateScope(clubId, role, scopeId, term);
		var held = positions.findByClubId(clubId).stream().filter(position -> position.getClubRoleId().equals(role.getId()) && position.getScopeId().equals(scopeId))
			.filter(position -> !"ENDED".equals(queries.lifecycleStatus(position))).map(PositionAssignment::getAccountId).collect(java.util.stream.Collectors.toSet());
		var eligible = memberships.findActiveByClub(clubId).stream().filter(member -> eligible(member, role, scopeId) && !held.contains(member.accountId())).toList();
		var names = accounts.namesOf(eligible.stream().map(MembershipView::accountId).toList());
		String department = role.getScopeType() == ScopeType.DEPARTMENT ? departments.findByClubIdAndIdIn(clubId, List.of(scopeId)).getFirst().getName() : null;
		return eligible.stream().map(member -> new PositionCandidateResponse(member.accountId(),
			names.containsKey(member.accountId()) ? names.get(member.accountId()).fullName() : "Không xác định tên", department))
			.sorted(Comparator.comparing(PositionCandidateResponse::fullName)).toList();
	}

	ClubRole target(UUID clubId, String value, UUID roleId) {
		PositionRole kind;
		try { kind = PositionRole.valueOf(value); } catch (IllegalArgumentException | NullPointerException error) { throw new BusinessException(ErrorCode.VALIDATION); }
		if (!kind.isStanding() && kind != PositionRole.EVENT_CUSTOM) throw new BusinessException(ErrorCode.VALIDATION);
		boolean custom = kind == PositionRole.CUSTOM || kind == PositionRole.EVENT_CUSTOM;
		if (custom && (roleId == null || roles.findByClubIdAndIdInAndArchivedAtIsNull(clubId, List.of(roleId)).stream().noneMatch(role -> role.getTemplateKey() == null))) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("roleId", "validation.position.role");
		}
		var result = custom
			? roleId == null ? java.util.Optional.<ClubRole>empty() : roles.findByClubIdAndIdInAndArchivedAtIsNull(clubId, List.of(roleId)).stream().findFirst()
			: roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, kind);
		var role = result.orElseThrow(() -> new BusinessException(ErrorCode.ROLE_MISSING));
		boolean event = role.getScopeType() == ScopeType.EVENT || role.getScopeType() == ScopeType.SUBCOMMITTEE;
		if ((custom && role.getTemplateKey() != null) || event != (kind == PositionRole.EVENT_CUSTOM)) throw new BusinessException(ErrorCode.VALIDATION);
		return role;
	}

	private PositionResponse assignEvent(UUID clubId, UUID actorId, CreatePositionRequest request) {
		access.scoped(clubId, actorId);
		var violations = validator.validate(request);
		if (!violations.isEmpty()) throw new ConstraintViolationException(violations);
		var role = target(clubId, request.role(), request.roleId());
		authority.requireLower(role.getLevel(), authority.require(clubId, actorId, "ORG-11", role.getScopeType().name(), request.scopeId()));
		var scope = eventScopes.findScope(clubId, role.getScopeType().name(), request.scopeId())
			.filter(item -> item.active()).orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION).withFieldError("scopeId", "validation.position.scope"));
		if (request.endOn().isBefore(request.startOn())) throw new BusinessException(ErrorCode.VALIDATION).withFieldError("endOn", "validation.position.dates");
		if (!eventScopes.eligibleAccounts(clubId, role.getScopeType().name(), request.scopeId()).contains(request.userId())) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("userId", "validation.position.person");
		}
		var granted = scopedPermissions.permissionsOf(clubId, actorId, role.getScopeType().name(), request.scopeId());
		var requested = permissions.findByRoleIdIn(List.of(role.getId())).stream().map(ClubRolePermission::getPermissionCode).toList();
		if (granted.status() != ClubPermissionResult.Status.RESOLVED || !granted.roleIdsByPermission().keySet().containsAll(requested)) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("roleId", "validation.role.permissions");
		}
		for (var existing : positions.findByClubIdAndAccountId(clubId, request.userId())) {
			if (!role.getId().equals(existing.getClubRoleId()) || !request.scopeId().equals(existing.getScopeId())) continue;
			var last = existing.getRevokedOn() == null ? existing.getEndOn() : existing.getRevokedOn();
			if (last != null && !last.isBefore(existing.getStartOn()) && !last.isBefore(request.startOn())
				&& !request.endOn().isBefore(existing.getStartOn())) throw new BusinessException(ErrorCode.ALREADY_HOLDS);
		}
		var position = PositionAssignment.assigned(clubId, request.userId(), role, request.scopeId(), request.startOn(), request.endOn(), actorId, null, scope.eventId());
		snapshots.capture(position, role);
		positions.saveAndFlush(position);
		var response = queries.response(position, actorId, false);
		journal.record(position, actorId, "GRANT_ROLE", request.startOn(), null, response, null);
		journal.notifyChange(position, actorId, "GRANT_ROLE", request.startOn(), response);
		return response;
	}

	TermView running(UUID clubId) {
		var term = terms.findCurrent(clubId).orElseThrow(() -> new BusinessException(ErrorCode.NO_RUNNING_TERM));
		if (term.status() == TermStatus.HANDING_OVER) throw new BusinessException(ErrorCode.HANDOVER_IN_PROGRESS);
		if (LocalDate.now(clock).isAfter(term.endOn())) throw new BusinessException(ErrorCode.TERM_OVERDUE);
		if (term.status() != TermStatus.RUNNING || LocalDate.now(clock).isBefore(term.startOn())) throw new BusinessException(ErrorCode.NO_RUNNING_TERM);
		return term;
	}

	void validateScope(UUID clubId, ClubRole role, UUID scopeId, TermView term) {
		if (role.getScopeType() == ScopeType.CLUB && clubId.equals(scopeId)) return;
		if (role.getScopeType() == ScopeType.DEPARTMENT && scopeId != null && departments.findByClubIdAndIdIn(clubId, List.of(scopeId)).stream()
			.anyMatch(department -> department.getStatus() == DepartmentStatus.ACTIVE && term.id().equals(department.getTermId()))) return;
		throw new BusinessException(ErrorCode.VALIDATION).withFieldError("scopeId", "validation.position.scope");
	}

	private boolean eligible(MembershipView member, ClubRole role, UUID scopeId) {
		return role.getClubId().equals(member.clubId()) && member.status() == MemberStatus.ACTIVE
			&& ((role.getTemplateKey() != PositionRole.DEPARTMENT_HEAD && role.getTemplateKey() != PositionRole.DEPARTMENT_VICE_HEAD) || scopeId.equals(member.mainDepartmentId()));
	}
}
