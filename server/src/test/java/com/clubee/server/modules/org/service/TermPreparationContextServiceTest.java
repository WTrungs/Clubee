package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TermPreparationContextServiceTest {

	@Mock private ClubPermissionQuery permissions;
	@Mock private DepartmentRepository departments;
	@Mock private MembershipQuery memberships;
	@InjectMocks private TermPreparationContextService service;

	@Test
	void acceptsSmallPermissionFromAnyRoleAndFailsClosedForUnresolvedPermissions() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		when(permissions.permissionsOf(club, person)).thenReturn(new ClubPermissionResult(
			ClubPermissionResult.Status.RESOLVED, Map.of("TERM-01", Set.of(UUID.randomUUID()))));
		assertThat(service.canManage(club, person)).isTrue();
		when(permissions.permissionsOf(club, person)).thenReturn(new ClubPermissionResult(
			ClubPermissionResult.Status.INCONSISTENT_DATA, Map.of()));
		assertThat(service.canManage(club, person)).isFalse();
		when(permissions.permissionsOf(club, person)).thenReturn(new ClubPermissionResult(
			ClubPermissionResult.Status.RESOLVED, Map.of("TERM-02", Set.of(UUID.randomUUID()))));
		assertThat(service.canManage(club, person)).isFalse();
	}

}
