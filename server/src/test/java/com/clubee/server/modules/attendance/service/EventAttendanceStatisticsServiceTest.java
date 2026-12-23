package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.attendance.api.EventAttendanceSummary;
import com.clubee.server.modules.attendance.api.EventDayTally;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.repository.AttendanceStatisticsRepository;
import com.clubee.server.modules.attendance.repository.EventDayRecord;
import com.clubee.server.modules.club.api.ClubAttendanceSettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.event.api.EventAttendanceInfo;
import com.clubee.server.modules.event.api.EventAttendanceQuery;
import com.clubee.server.modules.event.api.EventGuestSummary;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EventAttendanceStatisticsServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID EVENT_ID = UUID.randomUUID();

	private static final Instant START = Instant.parse("2026-12-17T01:00:00Z");

	private static final Instant END = Instant.parse("2026-12-19T10:00:00Z");

	private static final LocalDate FIRST = LocalDate.of(2026, 12, 17);

	private static final LocalDate SECOND = LocalDate.of(2026, 12, 18);

	private static final LocalDate THIRD = LocalDate.of(2026, 12, 19);

	private final UUID an = UUID.randomUUID();

	private final UUID binh = UUID.randomUUID();

	private final UUID chi = UUID.randomUUID();

	private final UUID dung = UUID.randomUUID();

	private final UUID walkIn = UUID.randomUUID();

	@Mock
	private EventAttendanceQuery eventQuery;

	@Mock
	private AttendanceStatisticsRepository repository;

	@Mock
	private ClubSettingsQuery clubSettingsQuery;

	@BeforeEach
	void setUp() {
		givenEvent(true);
		when(clubSettingsQuery.attendanceSettingsOf(CLUB_ID)).thenReturn(ClubAttendanceSettings.DEFAULTS);
		when(eventQuery.seatedMemberIds(EVENT_ID)).thenReturn(List.of(an, binh, chi));
		when(repository.findClosedDays(EVENT_ID)).thenReturn(Set.of(FIRST));
		when(repository.findEventRecords(EVENT_ID)).thenReturn(List.of(
			new EventDayRecord(an, FIRST, AttendanceStatus.PRESENT, false),
			new EventDayRecord(binh, FIRST, AttendanceStatus.ABSENT, false),
			new EventDayRecord(walkIn, FIRST, AttendanceStatus.LATE, true),
			new EventDayRecord(an, SECOND, AttendanceStatus.LATE, false),
			new EventDayRecord(dung, SECOND, AttendanceStatus.EXCUSED, false),
			new EventDayRecord(walkIn, SECOND, AttendanceStatus.PRESENT, true)));
	}

	@Test
	void closedDayCountsRecordsAndOpenDayCountsSeats() {
		EventAttendanceSummary summary = summaryAt(Instant.parse("2026-12-18T03:00:00Z"));

		assertThat(summary.days()).containsExactly(
			new EventDayTally(FIRST, true, 2, AttendanceTally.of(1, 1, 0, 1)),
			new EventDayTally(SECOND, false, 4, AttendanceTally.of(1, 1, 1, 0)),
			new EventDayTally(THIRD, false, 3, AttendanceTally.EMPTY));
		assertThat(summary.startedDays()).isEqualTo(2);
		assertThat(summary.presentDays()).isEqualTo(Map.of(an, 2L, walkIn, 2L));
	}

	@Test
	void firstDayStartsWithTheAttendanceLeadTime() {
		when(repository.findClosedDays(EVENT_ID)).thenReturn(Set.of());
		when(repository.findEventRecords(EVENT_ID)).thenReturn(List.of());

		assertThat(summaryAt(START.minusSeconds(15 * 60 + 1)).startedDays()).isZero();
		assertThat(summaryAt(START.minusSeconds(15 * 60)).startedDays()).isEqualTo(1);
		assertThat(summaryAt(Instant.parse("2026-12-17T16:59:59Z")).startedDays()).isEqualTo(1);
		assertThat(summaryAt(Instant.parse("2026-12-17T17:00:00Z")).startedDays()).isEqualTo(2);
	}

	@Test
	void eventWithoutAttendanceStillCountsGuests() {
		UUID present = UUID.randomUUID();
		givenEvent(false);
		when(repository.findCheckedInRegistrations(EVENT_ID)).thenReturn(Set.of(present, UUID.randomUUID()));
		when(eventQuery.listGuestRegistrations(EVENT_ID)).thenReturn(List.of(guest(present), guest(UUID.randomUUID())));

		assertThat(summaryAt(START)).isEqualTo(new EventAttendanceSummary(List.of(), 0, Map.of(), 1));
	}

	private EventAttendanceSummary summaryAt(Instant now) {
		return new EventAttendanceStatisticsService(eventQuery, repository, clubSettingsQuery,
			Clock.fixed(now, ClockConfig.ZONE)).summaryOf(CLUB_ID, EVENT_ID);
	}

	private void givenEvent(boolean available) {
		when(eventQuery.findEvent(CLUB_ID, EVENT_ID)).thenReturn(Optional.of(new EventAttendanceInfo(EVENT_ID, CLUB_ID,
			"CLB Guitar", "Hội trại", START, END, "Sân trường", available ? "ONGOING" : "CANCELLED", false, !available,
			available, UUID.randomUUID())));
	}

	private static EventGuestSummary guest(UUID registrationId) {
		return new EventGuestSummary(registrationId, "Khách Mời", "khach@example.com", "", "CODE", "CONFIRMED", true);
	}

}
