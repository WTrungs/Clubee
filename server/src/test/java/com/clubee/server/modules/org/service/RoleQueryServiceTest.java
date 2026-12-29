package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RoleQueryServiceTest {
	@Mock MembershipQuery memberships;
	@Mock ClubRoleRepository roles;
	@Mock ClubRolePermissionRepository permissions;
	@Mock ClubPermissionQuery permissionQuery;
	@Mock RoleHolderService holders;
	@Mock AccountDirectory accounts;
	@Mock com.clubee.server.modules.org.repository.PositionAssignmentRepository positions;
	private final UUID club = UUID.randomUUID();
	private final UUID person = UUID.randomUUID();

	@Test
	void rejectsOutsiders() {
		when(memberships.findCurrent(club, person)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service().list(club, person)).isInstanceOf(BusinessException.class);
	}

	@Test
	void managersReceiveSortedRolesAuthoritiesAndRestorableTemplates() {
		member(MemberStatus.ACTIVE);
		var manager = role("Quản lý", 1);
		var advisor = role("Cố vấn", 4);
		var other = role("Ban", 4);
		when(roles.findByClubIdAndArchivedAtIsNull(club)).thenReturn(List.of(advisor, manager, other));
		when(permissionQuery.permissionsOf(club, person)).thenReturn(new ClubPermissionResult(
			ClubPermissionResult.Status.RESOLVED, Map.of("ORG-04", Set.of(manager.getId()),
				"ORG-05", Set.of(manager.getId()), "ORG-06", Set.of(manager.getId()), "ORG-07", Set.of(manager.getId()))));
		when(holders.find(any(), any())).thenReturn(new RoleHolderService.Holders(
			Map.of(manager.getId(), Set.of(person), advisor.getId(), Set.of(person)), Map.of(manager.getId(), Set.of(person))));
		when(permissions.findByRoleIdIn(any())).thenReturn(List.of(ClubRolePermission.of(advisor.getId(), "MEM-01")));
		var result = service().list(club, person);
		assertThat(result.seesAll()).isTrue();
		assertThat(result.roles()).extracting(item -> item.name()).containsExactly("Quản lý", "Ban", "Cố vấn");
		assertThat(result.roles().get(1).allowedActions()).containsExactly("EDIT", "DELETE");
		assertThat(result.roles().get(2).allowedActions()).containsExactly("EDIT");
		assertThat(result.roles().get(2).holderCount()).isEqualTo(1);
		assertThat(result.roles().get(2).heldByMe()).isFalse();
		assertThat(result.roles().get(1).scopeEditable()).isTrue();
		assertThat(result.roles().get(2).scopeEditable()).isFalse();
		assertThat(result.roles().get(2).periodEditable()).isFalse();
		assertThat(result.roles().get(1).validFrom()).isNull();
		assertThat(result.authority().create()).isEqualTo(1);
		assertThat(result.missingTemplates()).doesNotContain("Chủ nhiệm").contains("Trưởng BTC");
		assertThat(result.allowedActions()).containsExactly("CREATE_ROLE", "RESTORE_TEMPLATES");
	}

	@Test
	void rosterMembersOnlySeeTheirEffectiveRolesWithoutGrantablePermissions() {
		for (var status : List.of(MemberStatus.PROBATION, MemberStatus.ACTIVE, MemberStatus.ON_LEAVE)) {
			member(status);
			var mine = role("Vai trò của tôi", 3);
			var hidden = role("Ẩn", 2);
			when(roles.findByClubIdAndArchivedAtIsNull(club)).thenReturn(List.of(hidden, mine));
			when(permissionQuery.permissionsOf(club, person)).thenReturn(new ClubPermissionResult(
				ClubPermissionResult.Status.RESOLVED, Map.of()));
			when(holders.find(any(), any())).thenReturn(new RoleHolderService.Holders(
				Map.of(mine.getId(), Set.of(person)), Map.of(mine.getId(), Set.of(person))));
			var result = service().list(club, person);
			assertThat(result.roles()).extracting(item -> item.id()).containsExactly(mine.getId());
			assertThat(result.seesAll()).isFalse();
			assertThat(result.grantable()).isEmpty();
			assertThat(result.authority().edit()).isNull();
		}
	}

	@Test
	void unresolvedPermissionsDoNotExposeManagementData() {
		member(MemberStatus.ACTIVE);
		when(permissionQuery.permissionsOf(club, person)).thenReturn(new ClubPermissionResult(
			ClubPermissionResult.Status.INCONSISTENT_DATA, Map.of()));
		assertThatThrownBy(() -> service().list(club, person)).isInstanceOf(BusinessException.class);
	}

	private void member(MemberStatus status) {
		when(memberships.findCurrent(club, person)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), club, person, status, LocalDate.of(2026, 1, 1))));
	}

	private ClubRole role(String name, int level) {
		var role = ClubRole.custom(club, name, level, ScopeType.CLUB, "blue", person);
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		return role;
	}

	private RoleQueryService service() {
		return new RoleQueryService(memberships, roles, permissions, permissionQuery, holders, positions, java.time.Clock.systemUTC(), accounts);
	}
}
