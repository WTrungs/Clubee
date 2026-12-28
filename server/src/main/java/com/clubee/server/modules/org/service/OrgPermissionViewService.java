package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubScopeQuery;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.dto.EffectivePermissionsResponse;
import com.clubee.server.modules.org.dto.PermissionCatalogResponse;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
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
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrgPermissionViewService {
	private final OrgMutationAccess access;
	private final MembershipQuery memberships;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final RoleHolderService holders;
	private final PositionAssignmentRepository positions;
	private final DepartmentRepository departments;
	private final TermApi terms;
	private final EventRoleHolderQuery events;
	private final com.clubee.server.modules.org.api.RecruitmentRoleSource recruitment;
	private final ClubScopeQuery clubs;
	private final AccountDirectory accounts;
	private final PermissionCatalog catalog;
	private final Clock clock;

	public PermissionCatalogResponse catalog() {
		String[] keys = {"CLB", "MEM", "ORG", "TERM", "REC", "ATT", "EVT", "TASK", "FIN", "AST", "DOC", "NOT", "KPI", "RPT"};
		String[] labels = {"CLB và tin tức", "Thành viên", "Cơ cấu và phân quyền", "Nhiệm kỳ và bàn giao", "Tuyển thành viên", "Sinh hoạt và điểm danh",
			"Sự kiện và ban tổ chức", "Công việc", "Tài chính", "Tài sản", "Tài liệu", "Thông báo", "Điểm đóng góp", "Báo cáo, nhật ký"};
		var modules = new ArrayList<PermissionCatalogResponse.Module>();
		for (int i = 0; i < keys.length; i++) modules.add(new PermissionCatalogResponse.Module(keys[i], labels[i]));
		var order = List.of(keys);
		var definitions = catalog.all().stream().sorted(Comparator.comparingInt((PermissionCatalog.Definition definition) -> order.indexOf(definition.module()))
			.thenComparing(PermissionCatalog.Definition::code))
			.map(definition -> new PermissionCatalogResponse.Permission(definition.code(), definition.module(), definition.action(), definition.label(),
				definition.dependsOn(), definition.scopes().stream().sorted().map(Enum::name).toList())).toList();
		return new PermissionCatalogResponse(List.copyOf(modules), definitions);
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public EffectivePermissionsResponse effective(UUID clubId, UUID actorId, UUID userId) {
		if (!memberships.findCurrent(clubId, actorId).map(member -> member.canAccessClub()).orElse(false)) throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		UUID target = userId == null ? actorId : userId;
		if (!actorId.equals(target)) access.read(clubId, actorId, "ORG-04");
		var member = memberships.findCurrent(clubId, target).filter(item -> item.canAccessClub())
			.orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
		var activeRoles = roles.findByClubIdAndArchivedAtIsNull(clubId);
		var byId = activeRoles.stream().collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		var effective = holders.find(clubId, activeRoles).effective();
		var held = new ArrayList<EffectivePermissionsResponse.Role>();
		var current = terms.findCurrent(clubId);
		for (var position : positions.findByClubIdAndAccountId(clubId, target)) {
            if (position.getRole() == com.clubee.server.modules.org.api.PositionRole.JUDGE) {
                var role = byId.get(position.getClubRoleId());
                if (role != null && RecruitmentPositionPeriod.effective(position, LocalDate.now(clock))
                        && recruitment.assigned(clubId, position.getScopeId(), target)
                        && effective.getOrDefault(role.getId(), Set.of()).contains(target)) {
                    recruitment.findScope(clubId, position.getScopeId()).filter(com.clubee.server.modules.org.api.RecruitmentRoleSource.Scope::open)
                        .ifPresent(scope -> held.add(view(role, scope.name())));
                }
                continue;
            }
			if (position.getRole() == com.clubee.server.modules.org.api.PositionRole.EVENT_CUSTOM) {
				LocalDate today = LocalDate.now(clock);
				if (position.getStartOn().isAfter(today) || position.getEndOn() == null || position.getEndOn().isBefore(today)
					|| position.getRevokedOn() != null && position.getRevokedOn().isBefore(today)) continue;
				var role = byId.get(position.getClubRoleId());
				if (role != null && role.effectiveOn(today) && events.eligibleAccounts(clubId, position.getScopeType().name(), position.getScopeId()).contains(target)) {
					var scope = events.findScope(clubId, position.getScopeType().name(), position.getScopeId()).orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN));
					held.add(view(role, scope.name()));
				}
				continue;
			}
			if (!effective.getOrDefault(position.getClubRoleId(), Set.of()).contains(target)
					|| current.isEmpty() || !StandingPositionPeriod.effective(position, current.get(), LocalDate.now(clock))) continue;
			var role = byId.get(position.getClubRoleId());
			String name;
			if (position.getScopeType() == ScopeType.CLUB) name = clubs.nameOf(clubId).orElse("CLB");
			else if (position.getScopeType() == ScopeType.DEPARTMENT) {
				var department = departments.findByClubIdAndIdIn(clubId, List.of(position.getScopeId())).stream().findFirst().orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN));
				if (department.getStatus() != com.clubee.server.modules.org.entity.DepartmentStatus.ACTIVE) continue;
				if ((role.getTemplateKey() == com.clubee.server.modules.org.api.PositionRole.DEPARTMENT_HEAD
						|| role.getTemplateKey() == com.clubee.server.modules.org.api.PositionRole.DEPARTMENT_VICE_HEAD)
						&& !department.getId().equals(member.mainDepartmentId())) continue;
				name = "Ban " + department.getName();
			} else continue;
			held.add(view(role, name));
		}
		for (var holder : events.findByClub(clubId)) {
			if (!target.equals(holder.accountId())) continue;
			var role = activeRoles.stream().filter(item -> item.getTemplateKey() == holder.role()).findFirst();
			if (role.isEmpty() || !role.get().effectiveOn(LocalDate.now(clock))) continue;
			UUID scopeId = holder.subcommitteeId() == null ? holder.eventId() : holder.subcommitteeId();
			var scope = events.findScope(clubId, role.get().getScopeType().name(), scopeId).orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN));
			held.add(view(role.get(), scope.name()));
		}
		Set<UUID> ids = held.stream().map(item -> item.id()).collect(Collectors.toSet());
		Map<String, Set<UUID>> sources = new HashMap<>();
		permissions.findByRoleIdIn(ids).forEach(permission -> {
			var definition = catalog.find(permission.getPermissionCode());
			if (definition.isEmpty() || !definition.get().scopes().contains(byId.get(permission.getRoleId()).getScopeType())) {
				throw new BusinessException(ErrorCode.FORBIDDEN);
			}
			sources.computeIfAbsent(permission.getPermissionCode(), ignored -> new HashSet<>()).add(permission.getRoleId());
		});
		var grants = catalog.all().stream().filter(definition -> sources.containsKey(definition.code()))
			.map(definition -> new EffectivePermissionsResponse.Grant(definition.code(), sources.get(definition.code()).stream().sorted().toList())).toList();
		var person = accounts.namesOf(List.of(target)).getOrDefault(target, new PersonName(target, "Người dùng không còn tồn tại"));
		return new EffectivePermissionsResponse(person, held.stream().sorted(Comparator.comparingInt(EffectivePermissionsResponse.Role::level)
			.thenComparing(EffectivePermissionsResponse.Role::name).thenComparing(EffectivePermissionsResponse.Role::scopeName)).toList(), grants);
	}

	private EffectivePermissionsResponse.Role view(ClubRole role, String scopeName) {
		return new EffectivePermissionsResponse.Role(role.getId(), role.getName(), role.getColor(), role.getLevel(), role.getScopeType().name(), scopeName);
	}
}
