package com.clubee.server.modules.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.OrgPositionChanged;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.dto.CreatePositionRequest;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.dto.RevokePositionRequest;
import com.clubee.server.modules.org.dto.UpdateRoleRequest;
import com.clubee.server.modules.org.service.PositionService;
import com.clubee.server.modules.org.service.RoleLifecycleService;
import com.clubee.server.modules.org.service.RoleManagementService;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.notification.api.Notice;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class OrgChangeNoticeIT {
	@Autowired ApplicationEventPublisher events;
	@Autowired TransactionTemplate transactions;
	@Autowired MembershipProvisioning memberships;
	@Autowired ClubAccess access;
	@Autowired TermApi terms;
	@Autowired RoleManagementService creates;
	@Autowired RoleLifecycleService roles;
	@Autowired PositionService positions;
	@Autowired Clock clock;
	@MockitoSpyBean Notifier notifier;

	@BeforeEach
	void suppressDelivery() {
		doNothing().when(notifier).notify(any(), any());
	}

	@Test
	void sendsOnlyAfterCommitAndNeverAfterRollback() {
		var change = new OrgPositionChanged(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
			"Cố vấn", "GRANT_ROLE", LocalDate.of(2027, 1, 2));
		transactions.executeWithoutResult(status -> {
			events.publishEvent(change);
			verifyNoInteractions(notifier);
			status.setRollbackOnly();
		});
		verifyNoInteractions(notifier);
		transactions.executeWithoutResult(status -> {
			events.publishEvent(change);
			verifyNoInteractions(notifier);
		});
		verify(notifier).notify(any(), any());
	}

	@Test
	void assignmentRevocationAndRoleEditNotifyAffectedHolders() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, actor, today);
		memberships.addFounder(club, first, today);
		memberships.addFounder(club, second, today);
		var term = terms.startFirstTerm(club, today, actor);
		access.initializeRoles(club);
		access.assignFounder(club, actor, today, term.endOn());
		verifyNoInteractions(notifier);
		var role = creates.create(club, actor, new CreateRoleRequest("Cố vấn", "blue", 3, "CLUB", List.of("MEM-01")));
		var assigned = positions.assign(club, actor, new CreatePositionRequest(first, "CUSTOM", role.id(), club, today, term.endOn()));
		positions.assign(club, actor, new CreatePositionRequest(second, "CUSTOM", role.id(), club, today, term.endOn()));
		verify(notifier, times(2)).notify(any(), any());
		clearInvocations(notifier);
		roles.update(club, actor, role.id(), new UpdateRoleRequest("Cố vấn mới", "blue", 3, List.of("MEM-01"), role.version()));
		@SuppressWarnings("unchecked")
		var recipients = ArgumentCaptor.forClass((Class<Collection<UUID>>) (Class<?>) Collection.class);
		var notice = ArgumentCaptor.forClass(Notice.class);
		verify(notifier).notify(recipients.capture(), notice.capture());
		assertThat(recipients.getValue()).containsExactlyInAnyOrder(first, second);
		assertThat(notice.getValue().target().type().name()).isEqualTo("ROLES");
		clearInvocations(notifier);
		positions.revoke(club, actor, assigned.id(), new RevokePositionRequest("Kết thúc phân công", today, assigned.version()));
		verify(notifier).notify(eq(List.of(first)), notice.capture());
		assertThat(notice.getValue().title()).contains("thu hồi");
	}
}
