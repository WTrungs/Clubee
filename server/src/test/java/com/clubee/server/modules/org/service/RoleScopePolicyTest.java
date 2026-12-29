package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class RoleScopePolicyTest {
	private final UUID club = UUID.randomUUID();
	private final UUID person = UUID.randomUUID();
	private final LocalDate today = LocalDate.of(2026, 12, 28);
	private final ClubRole role = ClubRole.custom(club, "Advisor", 3, ScopeType.CLUB, "blue", person);

	@Test
	void scheduledRevocationStillBlocksScopeChangeUntilItsLastEffectiveDay() {
		var position = position(today.minusDays(2));
		position.revoke(today.plusDays(1), Instant.now(), "Scheduled ending");
		assertThat(blocks(position, today)).isTrue();
		assertThat(blocks(position, today.plusDays(1))).isTrue();
		assertThat(blocks(position, today.plusDays(2))).isFalse();
	}

	@Test
	void futureAssignmentBlocksButCancellationBeforeStartDoesNot() {
		var position = position(today.plusDays(3));
		assertThat(blocks(position, today)).isTrue();
		position.revoke(today.plusDays(2), Instant.now(), "Canceled before start");
		assertThat(blocks(position, today)).isFalse();
	}

	@Test
	void endingOnTodayBlocksAndUnrelatedRoleDoesNot() {
		var position = position(today.minusDays(2));
		assertThat(blocks(position, today.plusDays(30))).isTrue();
		assertThat(blocks(position, today.plusDays(31))).isFalse();
		assertThat(RoleScopePolicy.hasPendingAssignment(List.of(position), UUID.randomUUID(), today)).isFalse();
	}

	private boolean blocks(PositionAssignment position, LocalDate day) {
		return RoleScopePolicy.hasPendingAssignment(List.of(position), role.getId(), day);
	}

	private PositionAssignment position(LocalDate start) {
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		return PositionAssignment.customStanding(club, person, role, ScopeType.CLUB, club, start, today.plusDays(30), person, UUID.randomUUID());
	}
}
