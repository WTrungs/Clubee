package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.dto.RoleResponse;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.api.AuditEntry;
import com.clubee.server.modules.org.api.AuditLog;
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class RoleManagementService {

	private final MembershipQuery memberships;
	private final ClubMutationLock clubMutationLock;
	private final ClubPermissionQuery permissionQuery;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final PermissionCatalog catalog;
	private final AccountDirectory accounts;
	private final AuditLog audit;
	private final JsonMapper jsonMapper;

	@Transactional
	public RoleResponse create(UUID clubId, UUID actorId, CreateRoleRequest request) {
		clubMutationLock.acquire(clubId);
		if (memberships.findCurrent(clubId, actorId).map(MembershipView::status).orElse(null) != MemberStatus.ACTIVE) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		ClubPermissionResult effective = permissionQuery.permissionsOf(clubId, actorId);
		if (effective.status() != ClubPermissionResult.Status.RESOLVED
				|| !effective.roleIdsByPermission().containsKey("ORG-05")) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		List<ClubRole> activeRoles = roles.findByClubIdAndArchivedAtIsNull(clubId);
		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		collator.setStrength(Collator.PRIMARY);
		if (activeRoles.stream().anyMatch(role -> collator.compare(role.getName(), request.name()) == 0)) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("name", "validation.role.nameTaken");
		}
		Map<UUID, ClubRole> byId = activeRoles.stream().collect(Collectors.toMap(ClubRole::getId, role -> role));
		int authority = authority(effective, byId, "ORG-05");
		if (request.level() <= authority) {
			throw new BusinessException(ErrorCode.LEVEL_TOO_HIGH);
		}
		if ("RECRUITMENT".equals(request.scopeType())) throw new BusinessException(ErrorCode.VALIDATION).withFieldError("scopeType", "validation.role.recruitmentScope");
		Set<String> requested = Set.copyOf(request.permissions());
		ScopeType scopeType = ScopeType.valueOf(request.scopeType());
		if (!catalog.validate(requested, scopeType).valid()
				|| !effective.roleIdsByPermission().keySet().containsAll(requested)) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("permissions", "validation.role.permissions");
		}
		RolePeriod.validate(request.validFrom(), request.validUntil());
		ClubRole role = ClubRole.custom(clubId, request.name(), request.level(), scopeType, request.color(), actorId);
		role.configurePeriod(request.validFrom(), request.validUntil());
		role = roles.saveAndFlush(role);
		List<String> codes = requested.stream().sorted().toList();
		for (var code : codes) permissions.save(ClubRolePermission.of(role.getId(), code));
		String snapshot = jsonMapper.writeValueAsString(Map.of("name", role.getName(), "color", role.getColor(),
				"level", role.getLevel(), "scopeType", role.getScopeType(), "permissions", codes, "validFrom", java.util.Objects.toString(role.getValidFrom(), ""),
				"validUntil", java.util.Objects.toString(role.getValidUntil(), "")));
		audit.record(new AuditEntry(clubId, actorId, "CREATE_ROLE", "ROLE", role.getId(), null, null, snapshot));
		PersonName creator = accounts.namesOf(List.of(actorId)).get(actorId);
		if (creator == null) {
			creator = new PersonName(actorId, "Người dùng không còn tồn tại");
		}
		List<String> actions = new ArrayList<>();
		if (request.level() > authority(effective, byId, "ORG-06")) {
			actions.add("EDIT");
		}
		if (request.level() > authority(effective, byId, "ORG-07")) {
			actions.add("DELETE");
		}
		return new RoleResponse(role.getId(), role.getName(), role.getColor(), role.getLevel(), role.getScopeType(),
				null, codes, 0, false, creator, role.getCreatedAt(), List.copyOf(actions), role.getVersion(), role.getValidFrom(), role.getValidUntil(), true, true);
	}

	private int authority(ClubPermissionResult effective, Map<UUID, ClubRole> rolesById, String code) {
		return effective.roleIdsByPermission().getOrDefault(code, Set.of()).stream().map(rolesById::get)
				.mapToInt(role -> role == null ? Integer.MAX_VALUE : role.getLevel()).min().orElse(Integer.MAX_VALUE);
	}
}
