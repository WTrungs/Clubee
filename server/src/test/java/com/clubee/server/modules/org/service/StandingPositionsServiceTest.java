package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.org.api.EventPosition;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class StandingPositionsServiceTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID PERSON = UUID.randomUUID();

	private static final UUID EVENT = UUID.randomUUID();

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

	private final PositionAssignmentRepository positions = mock(PositionAssignmentRepository.class);

	private final StandingPositionsService service = new StandingPositionsService(positions, null, null, null, null,
		null, null, null, null, null, null, null,
		Clock.fixed(Instant.parse("2026-12-28T03:00:00Z"), ClockConfig.ZONE));

	@Test
	void expiredCustomEventPositionsAreNoLongerOpen() {
		PositionAssignment endingToday = custom(TODAY);
		when(positions.findByClubIdAndAccountIdAndRevokedAtIsNull(CLUB, PERSON))
			.thenReturn(List.of(custom(TODAY.minusDays(1)), endingToday));

		assertThat(service.openEventPositionsOf(CLUB, PERSON)).extracting(EventPosition::id)
			.containsExactly(endingToday.getId());
	}

	private static PositionAssignment custom(LocalDate endOn) {
		ClubRole role = ClubRole.custom(CLUB, "Điều phối", 5, ScopeType.EVENT, "blue", PERSON);
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		PositionAssignment position = PositionAssignment.assigned(CLUB, PERSON, role, EVENT, TODAY.minusDays(10), endOn,
			PERSON, null, EVENT);
		ReflectionTestUtils.setField(position, "id", UUID.randomUUID());
		return position;
	}

}
