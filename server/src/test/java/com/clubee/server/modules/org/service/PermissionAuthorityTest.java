package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.ScopedPermissionQuery;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PermissionAuthorityTest {
	@Mock ScopedPermissionQuery query;
	@Mock ClubRoleRepository roles;

	@Test
	void authorityUsesOnlyRolesGrantingTheRequestedOperationAndRequiresStrictlyLowerLevel() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		var role = ClubRole.custom(club, "Gán", 3, ScopeType.CLUB, "blue", actor);
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		when(query.permissionsOf(club, actor, "CLUB", club)).thenReturn(new ClubPermissionResult(
			ClubPermissionResult.Status.RESOLVED, Map.of("ORG-11", Set.of(role.getId()))));
		when(roles.findByClubIdAndIdInAndArchivedAtIsNull(any(), any())).thenReturn(List.of(role));
		var service = new PermissionAuthority(query, roles);
		assertThat(service.require(club, actor, "ORG-11", "CLUB", club)).isEqualTo(3);
		service.requireLower(4, 3);
		assertThatThrownBy(() -> service.requireLower(3, 3)).isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> service.require(club, actor, "ORG-06", "CLUB", club)).isInstanceOf(BusinessException.class);
	}
}
