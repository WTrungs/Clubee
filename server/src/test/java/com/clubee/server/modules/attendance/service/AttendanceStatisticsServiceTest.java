package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.attendance.api.ActivityType;
import com.clubee.server.modules.attendance.api.AttendanceEntry;
import com.clubee.server.modules.attendance.api.AttendanceHistory;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.attendance.api.SessionTally;
import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.ActivityStatusCount;
import com.clubee.server.modules.attendance.repository.AttendanceStatisticsRepository;
import com.clubee.server.modules.attendance.repository.EventHistoryRow;
import com.clubee.server.modules.attendance.repository.SessionHistoryRow;
import com.clubee.server.modules.attendance.repository.StatusCount;
import com.clubee.server.modules.event.api.EventStatistics;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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

	@Mock
	private EventStatistics eventStatistics;

	private AttendanceStatisticsService service;

	@BeforeEach
	void setUp() {
		service = new AttendanceStatisticsService(repository, eventStatistics,
			Clock.fixed(NOW, ClockConfig.ZONE));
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
			new SessionTally(late.getId(), "Tập văn nghệ", LocalDate.of(2026, 12, 11), late.getDepartmentId(), false,
				AttendanceTally.EMPTY),
			new SessionTally(early.getId(), "Sinh hoạt tuần", LocalDate.of(2026, 12, 2), null, true,
				AttendanceTally.of(4, 1, 2, 3)));
	}

	@Test
	void noSessionMeansNoCountQuery() {
		when(repository.findStartedSessions(CLUB_ID, MONTH_START, MONTH_END, NOW)).thenReturn(List.of());

		assertThat(service.startedSessions(CLUB_ID, FROM, TO)).isEmpty();
		verify(repository, never()).countBySession(any());
	}

	@Test
	void historyMixesSessionsAndEventDaysNewestFirst() {
		UUID accountId = UUID.randomUUID();
		UUID campId = UUID.randomUUID();
		SessionHistoryRow weekly = new SessionHistoryRow(UUID.randomUUID(), UUID.randomUUID(), "Sinh hoạt tuần",
			Instant.parse("2026-12-04T17:30:00Z"), AttendanceStatus.LATE, AttendanceMethod.MANUAL, true);
		SessionHistoryRow music = new SessionHistoryRow(UUID.randomUUID(), UUID.randomUUID(), "Đêm nhạc",
			Instant.parse("2026-12-05T11:00:00Z"), AttendanceStatus.EXCUSED, AttendanceMethod.MANUAL, false);
		EventHistoryRow firstDay = new EventHistoryRow(UUID.randomUUID(), campId, LocalDate.of(2026, 12, 5),
			AttendanceStatus.PRESENT, AttendanceMethod.QR, false);
		EventHistoryRow secondDay = new EventHistoryRow(UUID.randomUUID(), campId, LocalDate.of(2026, 12, 6),
			AttendanceStatus.ABSENT, AttendanceMethod.MANUAL, false);
		when(repository.findSessionHistory(CLUB_ID, accountId, MONTH_START, MONTH_END))
			.thenReturn(List.of(weekly, music));
		when(repository.findEventHistory(CLUB_ID, accountId, FROM, TO)).thenReturn(List.of(firstDay, secondDay));
		when(eventStatistics.namesOf(List.of(campId))).thenReturn(Map.of(campId, "Hội trại"));

		AttendanceHistory history = service.historyOf(CLUB_ID, accountId, FROM, TO);

		assertThat(history.tally()).isEqualTo(AttendanceTally.of(1, 1, 1, 1));
		assertThat(history.entries()).containsExactly(
			new AttendanceEntry(secondDay.id(), ActivityType.EVENT, campId, "Hội trại", LocalDate.of(2026, 12, 6),
				"ABSENT", "MANUAL", false),
			new AttendanceEntry(music.id(), ActivityType.SESSION, music.sessionId(), "Đêm nhạc",
				LocalDate.of(2026, 12, 5), "EXCUSED", "MANUAL", false),
			new AttendanceEntry(firstDay.id(), ActivityType.EVENT, campId, "Hội trại", LocalDate.of(2026, 12, 5),
				"PRESENT", "QR", false),
			new AttendanceEntry(weekly.id(), ActivityType.SESSION, weekly.sessionId(), "Sinh hoạt tuần",
				LocalDate.of(2026, 12, 5), "LATE", "MANUAL", true));
	}

	@Test
	void tallyAddsSessionsAndEventDaysTogether() {
		UUID accountId = UUID.randomUUID();
		when(repository.countSessionStatuses(CLUB_ID, List.of(accountId), MONTH_START, MONTH_END)).thenReturn(List.of(
			new StatusCount(accountId, AttendanceStatus.PRESENT, 3),
			new StatusCount(accountId, AttendanceStatus.LATE, 1)));
		when(repository.countEventStatuses(CLUB_ID, List.of(accountId), FROM, TO)).thenReturn(List.of(
			new StatusCount(accountId, AttendanceStatus.PRESENT, 2),
			new StatusCount(accountId, AttendanceStatus.ABSENT, 1)));

		assertThat(service.tallyOf(CLUB_ID, accountId, FROM, TO)).isEqualTo(AttendanceTally.of(5, 1, 0, 1));
	}

	@Test
	void talliesKeepPeopleApartAndIncludeThoseWithoutRecords() {
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		UUID absentee = UUID.randomUUID();
		List<UUID> people = List.of(first, second, absentee);
		when(repository.countSessionStatuses(CLUB_ID, people, MONTH_START, MONTH_END)).thenReturn(List.of(
			new StatusCount(first, AttendanceStatus.PRESENT, 3), new StatusCount(second, AttendanceStatus.PRESENT, 1)));
		when(repository.countEventStatuses(CLUB_ID, people, FROM, TO)).thenReturn(List.of(
			new StatusCount(first, AttendanceStatus.PRESENT, 2), new StatusCount(second, AttendanceStatus.EXCUSED, 4)));

		assertThat(service.talliesOf(CLUB_ID, people, FROM, TO)).isEqualTo(Map.of(first,
			AttendanceTally.of(5, 0, 0, 0), second, AttendanceTally.of(1, 0, 4, 0), absentee, AttendanceTally.EMPTY));
	}

	@Test
	void nobodyNeedsNoTallyQuery() {
		assertThat(service.talliesOf(CLUB_ID, List.of(), FROM, TO)).isEmpty();
		verifyNoInteractions(repository);
	}

	private static Session session(String title, SessionScopeType scope, Instant startAt) {
		Session session = Session.create(CLUB_ID, scope, scope == SessionScopeType.CLUB ? null : UUID.randomUUID(),
			null, title, "", startAt, startAt.plus(Duration.ofHours(2)), "Phòng A", null, null, UUID.randomUUID());
		ReflectionTestUtils.setField(session, "id", UUID.randomUUID());
		return session;
	}

}
