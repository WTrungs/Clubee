package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.club.api.ScopedClubAction;
import com.clubee.server.modules.event.api.EventScopeInfo;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.task.dto.WorkloadScopeResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TaskClubActionsTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID ACCOUNT = UUID.randomUUID();

	private final TaskGuard guard = mock();

	private final EventTaskScopeProvider scopes = mock();

	private final TaskWorkloadService workload = mock();

	private final TaskClubActions source = new TaskClubActions(guard, scopes, workload);

	@BeforeEach
	void setUp() {
		lenient().when(guard.isActiveMember(CLUB, ACCOUNT)).thenReturn(true);
	}

	@Test
	void memberWithoutScopeGetsNothing() {
		assertThat(source.actionsOf(CLUB, ACCOUNT)).isEmpty();
	}

	@Test
	void subcommitteeLeadCanAssignWithoutSeeingWorkload() {
		when(scopes.listAssignableEventScopes(CLUB, ACCOUNT, false)).thenReturn(List.of(mock(EventScopeInfo.class)));

		assertThat(source.actionsOf(CLUB, ACCOUNT)).containsExactly(ScopedClubAction.ASSIGN_TASK);
	}

	@Test
	void workloadScopeOpensWorkloadAndTimeline() {
		when(guard.canAssignClubWide(CLUB, ACCOUNT)).thenReturn(true);
		when(workload.listScopes(CLUB, ACCOUNT)).thenReturn(List.of(new WorkloadScopeResponse("CLUB", null, "Toàn CLB")));

		assertThat(source.actionsOf(CLUB, ACCOUNT)).containsExactlyInAnyOrder(ScopedClubAction.ASSIGN_TASK,
			ScopedClubAction.VIEW_WORKLOAD, ScopedClubAction.VIEW_TIMELINE);
	}

	@Test
	void memberOnLeaveCannotAssign() {
		when(guard.isActiveMember(CLUB, ACCOUNT)).thenReturn(false);

		assertThat(source.actionsOf(CLUB, ACCOUNT)).doesNotContain(ScopedClubAction.ASSIGN_TASK);
	}

}
