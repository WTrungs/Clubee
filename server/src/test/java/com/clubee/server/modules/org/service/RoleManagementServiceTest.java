package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.report.api.AuditLog;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class RoleManagementServiceTest {

	private final UUID clubId = UUID.randomUUID();
	private final UUID actorId = UUID.randomUUID();
	private final UUID grantId = UUID.randomUUID();
	@Mock private MembershipQuery memberships;
	@Mock private ClubMutationLock clubMutationLock;
	@Mock private ClubPermissionQuery query;
	@Mock private ClubRoleRepository roles;
	@Mock private ClubRolePermissionRepository permissions;
	@Mock private AccountDirectory accounts;
	@Mock private AuditLog audit;
	private RoleManagementService service;

	@BeforeEach
	void setup() {
		service = new RoleManagementService(memberships, clubMutationLock, query, roles, permissions, new PermissionCatalog(), accounts,
			audit, JsonMapper.builder().build());
	}

	@Test
	void refusesNonMember() {
		when(memberships.findCurrent(clubId, actorId)).thenReturn(Optional.empty());
		assertCode(ErrorCode.NOT_A_MEMBER, request(3, List.of()));
		var order = org.mockito.Mockito.inOrder(clubMutationLock, memberships);
		order.verify(clubMutationLock).acquire(clubId);
		order.verify(memberships).findCurrent(clubId, actorId);
	}

	@Test
	void refusesUnresolvedPermissions() {
		active();
		when(query.permissionsOf(clubId, actorId)).thenReturn(new ClubPermissionResult(ClubPermissionResult.Status.INCONSISTENT_DATA, Map.of()));
		assertCode(ErrorCode.FORBIDDEN, request(3, List.of()));
	}

	@Test
	void authorityComesFromRoleGrantingCreate() {
		setupAuthority();
		ClubRole higher = ClubRole.custom(clubId, "Role khác", 1, ScopeType.CLUB, "green", actorId);
		ReflectionTestUtils.setField(higher, "id", UUID.randomUUID());
		ClubRole grant = ClubRole.custom(clubId, "Người quản lý", 2, ScopeType.CLUB, "blue", actorId);
		ReflectionTestUtils.setField(grant, "id", grantId);
		when(roles.findByClubIdAndArchivedAtIsNull(clubId)).thenReturn(List.of(higher, grant));
		assertCode(ErrorCode.LEVEL_TOO_HIGH, request(2, List.of()));
	}

	@Test
	void refusesPermissionOutsideGrantableSet() {
		setupAuthority();
		assertCode(ErrorCode.VALIDATION, request(3, List.of("FIN-02")));
	}

	@Test
	void createsRoleAndRecordsAudit() {
		setupAuthority();
		when(roles.saveAndFlush(any())).thenAnswer(invocation -> {
			ClubRole role = invocation.getArgument(0);
			ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
			return role;
		});
		var response = service.create(clubId, actorId, request(3, List.of()));
		assertThat(response.name()).isEqualTo("Cố vấn");
		assertThat(response.holderCount()).isZero();
		verify(audit).record(any());
	}

	private void active() {
		MembershipView member = org.mockito.Mockito.mock(MembershipView.class);
		when(member.status()).thenReturn(MemberStatus.ACTIVE);
		when(memberships.findCurrent(clubId, actorId)).thenReturn(Optional.of(member));
	}

	private void setupAuthority() {
		active();
		ClubRole grant = ClubRole.custom(clubId, "Người quản lý", 2, ScopeType.CLUB, "blue", actorId);
		ReflectionTestUtils.setField(grant, "id", grantId);
		when(query.permissionsOf(clubId, actorId)).thenReturn(new ClubPermissionResult(ClubPermissionResult.Status.RESOLVED,
			Map.of("ORG-05", Set.of(grantId))));
		when(roles.findByClubIdAndArchivedAtIsNull(clubId)).thenReturn(List.of(grant));
	}

	private CreateRoleRequest request(int level, List<String> permissions) {
		return new CreateRoleRequest("Cố vấn", "blue", level, "CLUB", permissions);
	}

	private void assertCode(ErrorCode code, CreateRoleRequest request) {
		assertThatThrownBy(() -> service.create(clubId, actorId, request)).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}
}
