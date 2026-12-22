package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.attendance.api.SessionTally;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.ActivityStatusCount;
import com.clubee.server.modules.attendance.repository.AttendanceStatisticsRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AttendanceStatisticsServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	private static final Instant MONTH_START = Instant.parse("2026-11-30T17:00:00Z");

	private static final Instant MONTH_END = Instant.parse("2026-12-31T17:00:00Z");

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);

	private static final LocalDate TO = LocalDate.of(2026, 12, 31);

	@Mock
	private AttendanceStatisticsRepository repository;

	private AttendanceStatisticsService service;

	@BeforeEach
	void setUp() {
		service = new AttendanceStatisticsService(repository, Clock.fixed(NOW, ClockConfig.ZONE));
	}

	@Test
	void sessionsKeepOrderAndCarryTheirOwnTally() {
		Session late = session("Tập văn nghệ", SessionScopeType.DEPARTMENT, Instant.parse("2026-12-10T18:00:00Z"));
		Session early = session("Sinh hoạt tuần", SessionScopeType.CLUB, Instant.parse("2026-12-02T11:00:00Z"));
		ReflectionTestUtils.setField(early, "attendanceClosedAt", NOW);
		when(repository.findStartedSessions(CLUB_ID, MONTH_START, MONTH_END, NOW)).thenReturn(List.of(late, early));
		when(repository.countBySession(List.of(late.getId(), early.getId()))).thenReturn(List.of(
			new ActivityStatusCount(early.getId(), AttendanceStatus.PRESENT, 4),
			new ActivityStatusCount(early.getId(), AttendanceStatus.LATE, 1),
			new ActivityStatusCount(early.getId(), AttendanceStatus.EXCUSED, 2),
			new ActivityStatusCount(early.getId(), AttendanceStatus.ABSENT, 3)));

		assertThat(service.startedSessions(CLUB_ID, FROM, TO)).containsExactly(
			new SessionTally(late.getId(), "Tập văn nghệ", LocalDate.of(2026, 12, 11), false, false,
				AttendanceTally.EMPTY),
			new SessionTally(early.getId(), "Sinh hoạt tuần", LocalDate.of(2026, 12, 2), true, true,
				AttendanceTally.of(4, 1, 2, 3)));
	}

	@Test
	void noSessionMeansNoCountQuery() {
		when(repository.findStartedSessions(CLUB_ID, MONTH_START, MONTH_END, NOW)).thenReturn(List.of());

		assertThat(service.startedSessions(CLUB_ID, FROM, TO)).isEmpty();
		verify(repository, never()).countBySession(any());
	}

	private static Session session(String title, SessionScopeType scope, Instant startAt) {
		Session session = Session.create(CLUB_ID, scope, scope == SessionScopeType.CLUB ? null : UUID.randomUUID(),
			null, title, "", startAt, startAt.plus(Duration.ofHours(2)), "Phòng A", null, null, UUID.randomUUID());
		ReflectionTestUtils.setField(session, "id", UUID.randomUUID());
		return session;
	}

}
