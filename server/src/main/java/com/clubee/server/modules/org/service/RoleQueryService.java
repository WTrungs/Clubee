package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.dto.RoleListResponse;
import com.clubee.server.modules.org.dto.RoleResponse;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RoleQueryService {
	private final MembershipQuery memberships;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final ClubPermissionQuery permissionQuery;
	private final RoleHolderService holders;
	private final com.clubee.server.modules.org.repository.PositionAssignmentRepository positions;
	private final java.time.Clock clock;
	private final AccountDirectory accounts;

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public RoleListResponse list(UUID clubId, UUID actorId) {
		if (!memberships.findCurrent(clubId, actorId).map(MembershipView::canAccessClub).orElse(false)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		var effective = permissionQuery.permissionsOf(clubId, actorId);
		if (effective.status() == ClubPermissionResult.Status.INCONSISTENT_DATA) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		var activeRoles = roles.findByClubIdAndArchivedAtIsNull(clubId);
		var byId = activeRoles.stream().collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		var held = holders.find(clubId, activeRoles);
		var grants = effective.roleIdsByPermission();
		boolean seesAll = grants.containsKey("ORG-04");
		Integer create = authority(grants, byId, "ORG-05");
		Integer edit = authority(grants, byId, "ORG-06");
		Integer delete = authority(grants, byId, "ORG-07");
		var visible = activeRoles.stream().filter(role -> seesAll
			|| held.effective().getOrDefault(role.getId(), Set.of()).contains(actorId)).toList();
		var codes = visible.isEmpty() ? Map.<UUID, List<ClubRolePermission>>of()
			: permissions.findByRoleIdIn(visible.stream().map(ClubRole::getId).toList()).stream()
				.collect(Collectors.groupingBy(ClubRolePermission::getRoleId));
		var assignments = positions.findByClubId(clubId);
		var today = java.time.LocalDate.now(clock);
		var creators = accounts.namesOf(visible.stream().map(ClubRole::getCreatedBy)
			.filter(java.util.Objects::nonNull).distinct().toList());
		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		List<RoleResponse> result = visible.stream()
			.sorted(Comparator.comparingInt(ClubRole::getLevel).thenComparing(ClubRole::getName, collator)
				.thenComparing(ClubRole::getId))
			.map(role -> {
				boolean mine = held.effective().getOrDefault(role.getId(), Set.of()).contains(actorId);
				int count = held.listed().getOrDefault(role.getId(), Set.of()).size();
				List<String> actions = new ArrayList<>();
				if (edit != null && role.getLevel() > edit) actions.add("EDIT");
				if (delete != null && role.getLevel() > delete && !mine && count == 0) actions.add("DELETE");
				return new RoleResponse(role.getId(), role.getName(), role.getColor(), role.getLevel(),
					role.getScopeType(), role.getTemplateKey() == null ? null : role.getTemplateKey().name(),
					codes.getOrDefault(role.getId(), List.of()).stream().map(ClubRolePermission::getPermissionCode)
						.sorted().toList(), count, mine,
					role.getCreatedBy() == null ? null : creators.get(role.getCreatedBy()), role.getCreatedAt(),
					List.copyOf(actions), role.getVersion(), role.getValidFrom(), role.getValidUntil(),
					role.getTemplateKey() == null && !mine && count == 0
						&& !RoleScopePolicy.hasPendingAssignment(assignments, role.getId(), today),
					!held.listed().getOrDefault(role.getId(), Set.of()).contains(actorId));
			}).toList();
		var present = activeRoles.stream().map(ClubRole::getTemplateKey).collect(Collectors.toSet());
		var missing = RoleTemplates.ALL.stream().filter(template -> !present.contains(template.key())
			&& delete != null && template.level() > delete).map(template -> template.key().title()).toList();
		List<String> actions = new ArrayList<>();
		if (create != null) actions.add("CREATE_ROLE");
		if (!missing.isEmpty()) actions.add("RESTORE_TEMPLATES");
		if (grants.containsKey("ORG-08")) actions.add("CREATE_GROUP");
		return new RoleListResponse(result, missing, seesAll ? grants.keySet().stream().sorted().toList() : List.of(),
			new RoleListResponse.Authority(create, edit, delete), List.copyOf(actions), seesAll);
	}

	private Integer authority(Map<String, Set<UUID>> grants, Map<UUID, ClubRole> roles, String code) {
		var sources = grants.getOrDefault(code, Set.of());
		if (sources.stream().anyMatch(id -> !roles.containsKey(id))) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		return sources.stream().map(roles::get).map(ClubRole::getLevel).min(Integer::compareTo).orElse(null);
	}
}
