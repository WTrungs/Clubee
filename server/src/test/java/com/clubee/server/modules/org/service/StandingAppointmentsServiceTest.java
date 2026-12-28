package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StandingAppointmentsServiceTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID ACTOR = UUID.randomUUID();

	private static final UUID POSITION = UUID.randomUUID();

	private static final UUID ROLE = UUID.randomUUID();

	private static final LocalDate TODAY = LocalDate.of(2026, 5, 10);

	private final PositionAssignmentRepository positions = mock(PositionAssignmentRepository.class);

	private final ClubRoleRepository roles = mock(ClubRoleRepository.class);

	private final StandingPositions standing = mock(StandingPositions.class);

	private final TermApi terms = mock(TermApi.class);

	private final StandingAppointmentsService service = new StandingAppointmentsService(positions, roles, standing, null,
		null, terms, null, null, null, Clock.fixed(Instant.parse("2026-05-10T03:00:00Z"), ClockConfig.ZONE));

	@BeforeEach
	void setUp() {
		PositionAssignment position = mock(PositionAssignment.class);
		lenient().when(position.getId()).thenReturn(POSITION);
		lenient().when(position.getRole()).thenReturn(PositionRole.TREASURER);
		lenient().when(position.getClubRoleId()).thenReturn(ROLE);
		lenient().when(positions.findByClubIdAndIdIn(eq(CLUB), any())).thenReturn(List.of(position));
		authority(OptionalInt.of(1));
		term(TermStatus.RUNNING, TODAY.plusDays(30));
		role(2);
	}

	@Test
	void lowerRolesCanBeAppointedWhileTheTermRuns() {
		assertThat(block()).isNull();
	}

	@Test
	void permissionIsCheckedBeforeTheTermAndTheTermBeforeTheLevel() {
		role(1);
		assertThat(block()).isEqualTo(ErrorCode.LEVEL_TOO_HIGH);

		lenient().when(terms.findCurrent(CLUB)).thenReturn(Optional.empty());
		assertThat(block()).isEqualTo(ErrorCode.NO_RUNNING_TERM);

		term(TermStatus.RUNNING, TODAY.minusDays(1));
		assertThat(block()).isEqualTo(ErrorCode.TERM_OVERDUE);

		term(TermStatus.HANDING_OVER, TODAY.minusDays(1));
		assertThat(block()).isEqualTo(ErrorCode.HANDOVER_IN_PROGRESS);

		authority(OptionalInt.empty());
		assertThat(block()).isEqualTo(ErrorCode.FORBIDDEN);
	}

	@Test
	void archivedRolesHaveNoNewHolders() {
		lenient().when(roles.findByClubIdAndArchivedAtIsNull(CLUB)).thenReturn(List.of());

		assertThat(block()).isEqualTo(ErrorCode.ROLE_MISSING);
	}

	@Test
	void eventPositionsOnlyNeedTheirRoleToStillExist() {
		PositionAssignment lead = mock(PositionAssignment.class);
		lenient().when(lead.getId()).thenReturn(POSITION);
		lenient().when(lead.getRole()).thenReturn(PositionRole.EVENT_LEAD);
		lenient().when(positions.findByClubIdAndIdIn(eq(CLUB), any())).thenReturn(List.of(lead));
		authority(OptionalInt.empty());
		assertThat(block()).isEqualTo(ErrorCode.ROLE_MISSING);

		ClubRole role = mock(ClubRole.class);
		lenient().when(role.getId()).thenReturn(ROLE);
		lenient().when(role.getTemplateKey()).thenReturn(PositionRole.EVENT_LEAD);
		lenient().when(roles.findByClubIdAndArchivedAtIsNull(CLUB)).thenReturn(List.of(role));
		assertThat(block()).isNull();
	}

	private ErrorCode block() {
		return service.blocksOf(CLUB, ACTOR, List.of(POSITION)).get(POSITION);
	}

	private void authority(OptionalInt level) {
		lenient().when(standing.authorityOf(CLUB, ACTOR, Permission.ORG_11)).thenReturn(level);
	}

	private void role(int level) {
		ClubRole role = mock(ClubRole.class);
		lenient().when(role.getId()).thenReturn(ROLE);
		lenient().when(role.getLevel()).thenReturn(level);
		lenient().when(roles.findByClubIdAndArchivedAtIsNull(CLUB)).thenReturn(List.of(role));
	}

	private void term(TermStatus status, LocalDate endOn) {
		TermView term = new TermView(UUID.randomUUID(), CLUB, "Nhiệm kỳ 2026", TODAY.minusDays(60), endOn, status);
		lenient().when(terms.findCurrent(CLUB)).thenReturn(Optional.of(term));
	}

}
