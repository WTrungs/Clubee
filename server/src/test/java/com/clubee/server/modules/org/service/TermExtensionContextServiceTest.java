package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TermExtensionContextServiceTest {
	private static final UUID CLUB = UUID.randomUUID();
	private static final UUID USER = UUID.randomUUID();
	private static final TermView TERM = new TermView(UUID.randomUUID(), CLUB, "Nhiệm kỳ",
		LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), TermStatus.RUNNING);
	@Mock private ClubPermissionQuery permissions;
	@Mock private PositionAssignmentRepository positions;
	@Mock private ClubRoleRepository roles;
	private TermExtensionContextService service;
	private ClubRole custom;

	@BeforeEach
	void setUp() {
		service = new TermExtensionContextService(permissions, positions, roles);
		custom = ClubRole.custom(CLUB, "Điều phối", 2, ScopeType.CLUB, "blue", USER);
		ReflectionTestUtils.setField(custom, "id", UUID.randomUUID());
	}

	@Test
	void usesTerm02RegardlessOfRoleTemplate() {
		when(permissions.permissionsOf(CLUB, USER)).thenReturn(new ClubPermissionResult(ClubPermissionResult.Status.RESOLVED,
			Map.of("TERM-01", Set.of(custom.getId()))));
		assertThat(service.canExtend(CLUB, USER)).isFalse();
		when(permissions.permissionsOf(CLUB, USER)).thenReturn(new ClubPermissionResult(ClubPermissionResult.Status.RESOLVED,
			Map.of("TERM-02", Set.of(custom.getId()))));
		assertThat(service.canExtend(CLUB, USER)).isTrue();
	}

	@Test
	void sharesSelectionForPreviewAndMutationIncludingCustomAndFutureAssignments() {
		var matching = assigned(TERM.endOn());
		var future = assigned(TERM.endOn());
		future.adjustPeriod(TERM.endOn().minusDays(2), TERM.endOn());
		var shorter = assigned(TERM.endOn().minusDays(10));
		var revoked = assigned(TERM.endOn());
		revoked.revoke(TERM.startOn(), Instant.now(), "Đã thu hồi");
		var otherTerm = assigned(TERM.endOn());
		ReflectionTestUtils.setField(otherTerm, "termId", UUID.randomUUID());
		var event = assigned(TERM.endOn());
		ReflectionTestUtils.setField(event, "role", PositionRole.EVENT_LEAD);
		when(positions.findByClubId(CLUB)).thenReturn(List.of(matching, future, shorter, revoked, otherTerm, event));
		when(roles.findByClubIdAndIdIn(CLUB, List.of(custom.getId()))).thenReturn(List.of(custom));
		assertThat(service.count(TERM)).isEqualTo(2);
		var moved = service.extend(TERM, TERM.endOn().plusDays(30));
		assertThat(moved).extracting(entry -> entry.id()).containsExactlyInAnyOrder(matching.getId(), future.getId());
		assertThat(matching.getEndOn()).isEqualTo(TERM.endOn().plusDays(30));
		assertThat(shorter.getEndOn()).isEqualTo(TERM.endOn().minusDays(10));
		assertThat(revoked.getEndOn()).isEqualTo(TERM.endOn());
		assertThat(otherTerm.getEndOn()).isEqualTo(TERM.endOn());
		assertThat(event.getEndOn()).isEqualTo(TERM.endOn());
	}

	@Test
	void refusesInconsistentPeriodOrMissingTermWithoutWriting() {
		var invalid = assigned(TERM.endOn());
		invalid.adjustPeriod(TERM.startOn().minusDays(1), TERM.endOn());
		when(positions.findByClubId(CLUB)).thenReturn(List.of(invalid));
		assertInconsistent();
		invalid.adjustPeriod(TERM.startOn(), TERM.endOn());
		ReflectionTestUtils.setField(invalid, "termId", null);
		assertInconsistent();
		verify(positions, never()).saveAndFlush(any());
	}

	private void assertInconsistent() {
		assertThatThrownBy(() -> service.extend(TERM, TERM.endOn().plusDays(30)))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.ORG_DATA_INCONSISTENT));
	}

	private PositionAssignment assigned(LocalDate end) {
		var result = PositionAssignment.customStanding(CLUB, USER, custom, ScopeType.CLUB, CLUB, TERM.startOn(), end, USER, TERM.id());
		ReflectionTestUtils.setField(result, "id", UUID.randomUUID());
		return result;
	}
}
