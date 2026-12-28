package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.dto.RoleListResponse;
import com.clubee.server.modules.org.dto.RoleResponse;
import com.clubee.server.modules.org.dto.UpdateRoleRequest;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.api.AuditEntry;
import com.clubee.server.modules.org.api.AuditLog;
import com.clubee.server.modules.org.api.OrgRoleChanged;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class RoleLifecycleService {
	private final OrgMutationAccess access;
	private final PermissionAuthority authority;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final RoleHolderService holders;
	private final com.clubee.server.modules.org.repository.PositionAssignmentRepository positions;
	private final RoleQueryService queries;
	private final PermissionCatalog catalog;
	private final GovernanceContinuity governance;
	private final AuditLog audit;
	private final JsonMapper json;
	private final Validator validator;
	private final Clock clock;
	private final ApplicationEventPublisher events;

	@Transactional
	public RoleResponse update(UUID clubId, UUID actorId, UUID roleId, UpdateRoleRequest request) {
		var grants = access.require(clubId, actorId, "ORG-06");
		var role = find(clubId, roleId);
		int level = authority.require(clubId, actorId, "ORG-06", "CLUB", clubId);
		authority.requireLower(role.getLevel(), level);
		OrgMutationAccess.version(request.version(), role.getVersion());
		var violations = validator.validate(request);
		if (!violations.isEmpty()) throw new ConstraintViolationException(violations);
		uniqueName(clubId, roleId, request.name());
		RolePeriod.validate(request.validFrom(), request.validUntil());
		var scope = request.scopeType() == null ? role.getScopeType() : com.clubee.server.modules.org.entity.ScopeType.valueOf(request.scopeType());
		boolean scopeChanged = scope != role.getScopeType();
		if (scopeChanged && scope == com.clubee.server.modules.org.entity.ScopeType.RECRUITMENT) throw new BusinessException(ErrorCode.VALIDATION).withFieldError("scopeType", "validation.role.recruitmentScope");
		boolean periodChanged = !java.util.Objects.equals(role.getValidFrom(), request.validFrom())
			|| !java.util.Objects.equals(role.getValidUntil(), request.validUntil());
		Set<String> old = codes(roleId);
		Set<String> requested = Set.copyOf(request.permissions());
		var held = holders.find(clubId, roles.findByClubIdAndArchivedAtIsNull(clubId));
		if ((scopeChanged || periodChanged) && held.listed().getOrDefault(roleId, Set.of()).contains(actorId)) throw new BusinessException(ErrorCode.OWN_ROLE);
		boolean mine = held.effective().getOrDefault(roleId, Set.of()).contains(actorId);
		if (mine && (!requested.containsAll(old) || request.level() != role.getLevel() || scopeChanged || periodChanged)) throw new BusinessException(ErrorCode.OWN_ROLE);
		if (scopeChanged && (role.getTemplateKey() != null || !held.listed().getOrDefault(roleId, Set.of()).isEmpty()
			|| RoleScopePolicy.hasPendingAssignment(positions.findByClubId(clubId), roleId, java.time.LocalDate.now(clock)))) {
			throw new BusinessException(ErrorCode.ROLE_IN_USE);
		}
		authority.requireLower(request.level(), level);
		Set<String> changed = new HashSet<>(old);
		changed.addAll(requested);
		Set<String> unchanged = new HashSet<>(old);
		unchanged.retainAll(requested);
		changed.removeAll(unchanged);
		if (!catalog.validate(requested, scope).valid()
				|| !grants.roleIdsByPermission().keySet().containsAll(scopeChanged || periodChanged ? requested : changed)) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("permissions", "validation.role.permissions");
		}
		String before = snapshot(role);
		role.change(request.name(), request.color(), request.level());
		role.changeScope(scope);
		role.configurePeriod(request.validFrom(), request.validUntil());
		replacePermissions(roleId, requested);
		roles.saveAndFlush(role);
		governance.require(clubId);
		audit.record(new AuditEntry(clubId, actorId, "UPDATE_ROLE", "ROLE", roleId, null, before, snapshot(role)));
		events.publishEvent(new OrgRoleChanged(clubId, actorId, roleId, role.getName(),
			List.copyOf(held.listed().getOrDefault(roleId, Set.of()))));
		return queries.list(clubId, actorId).roles().stream().filter(item -> item.id().equals(roleId)).findFirst().orElseThrow();
	}

	@Transactional
	public void archive(UUID clubId, UUID actorId, UUID roleId, Long version) {
		access.require(clubId, actorId, "ORG-07");
		var role = find(clubId, roleId);
		authority.requireLower(role.getLevel(), authority.require(clubId, actorId, "ORG-07", "CLUB", clubId));
		OrgMutationAccess.version(version, role.getVersion());
		var held = holders.find(clubId, roles.findByClubIdAndArchivedAtIsNull(clubId));
		if (held.effective().getOrDefault(roleId, Set.of()).contains(actorId)) throw new BusinessException(ErrorCode.OWN_ROLE);
		if (!held.listed().getOrDefault(roleId, Set.of()).isEmpty()) throw new BusinessException(ErrorCode.ROLE_IN_USE);
		String before = snapshot(role);
		role.archive(Instant.now(clock));
		roles.saveAndFlush(role);
		audit.record(new AuditEntry(clubId, actorId, "ARCHIVE_ROLE", "ROLE", roleId, null, before, null));
	}

	@Transactional
	public RoleListResponse restore(UUID clubId, UUID actorId) {
		access.require(clubId, actorId, "ORG-07");
		int level = authority.require(clubId, actorId, "ORG-07", "CLUB", clubId);
		var present = roles.findByClubIdAndArchivedAtIsNull(clubId).stream().map(role -> role.getTemplateKey()).collect(Collectors.toSet());
		var missing = RoleTemplates.ALL.stream().filter(template -> !present.contains(template.key()) && template.level() > level).toList();
		if (missing.isEmpty()) throw new BusinessException(ErrorCode.NOTHING_TO_RESTORE);
		for (var template : missing) uniqueName(clubId, null, template.key().title());
		for (var template : missing) {
			var role = roles.saveAndFlush(ClubRole.restored(clubId, template.key(), template.level(), template.scope(), template.color(), actorId));
			template.permissions().forEach(code -> permissions.save(ClubRolePermission.of(role.getId(), code)));
			audit.record(new AuditEntry(clubId, actorId, "RESTORE_ROLE_TEMPLATE", "ROLE", role.getId(), null, null, snapshot(role)));
		}
		return queries.list(clubId, actorId);
	}

	private ClubRole find(UUID clubId, UUID roleId) {
		return roles.findByClubIdAndIdInAndArchivedAtIsNull(clubId, List.of(roleId)).stream().findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.ROLE_NOT_FOUND));
	}

	private Set<String> codes(UUID roleId) {
		return permissions.findByRoleIdIn(List.of(roleId)).stream().map(permission -> permission.getPermissionCode()).collect(Collectors.toSet());
	}

	private void replacePermissions(UUID roleId, Set<String> requested) {
		Set<String> stored = new HashSet<>();
		for (var permission : permissions.findByRoleId(roleId)) {
			stored.add(permission.getPermissionCode());
			permission.changeEnabled(requested.contains(permission.getPermissionCode()));
			permissions.save(permission);
		}
		requested.stream().filter(code -> !stored.contains(code)).forEach(code -> permissions.save(ClubRolePermission.of(roleId, code)));
	}

	private String snapshot(ClubRole role) {
		return json.writeValueAsString(Map.of("name", role.getName(), "color", role.getColor(), "level", role.getLevel(),
			"scopeType", role.getScopeType(), "permissions", codes(role.getId()).stream().sorted().toList(),
			"validFrom", java.util.Objects.toString(role.getValidFrom(), ""), "validUntil", java.util.Objects.toString(role.getValidUntil(), "")));
	}

	private void uniqueName(UUID clubId, UUID except, String name) {
		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		collator.setStrength(Collator.PRIMARY);
		if (roles.findByClubIdAndArchivedAtIsNull(clubId).stream()
			.anyMatch(role -> !role.getId().equals(except) && collator.compare(role.getName(), name) == 0)) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("name", "validation.role.nameTaken");
		}
	}
}
