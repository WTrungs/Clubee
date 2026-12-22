package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.api.EventAttendanceStatistics;
import com.clubee.server.modules.attendance.api.EventAttendanceSummary;
import com.clubee.server.modules.attendance.api.EventDayTally;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventAttendanceStatisticsService implements EventAttendanceStatistics {

	private final EventAttendanceQuery eventQuery;

	private final AttendanceStatisticsRepository repository;

	private final ClubSettingsQuery clubSettingsQuery;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public EventAttendanceSummary summaryOf(UUID clubId, UUID eventId) {
		EventAttendanceInfo event = eventQuery.findEvent(clubId, eventId)
			.filter(EventAttendanceInfo::availableForAttendance)
			.orElse(null);
		if (event == null) {
			return new EventAttendanceSummary(List.of(), 0, Map.of(), guestsCheckedIn(eventId));
		}
		List<LocalDate> days = EventAttendanceService.daysOf(event);
		Set<LocalDate> closedDays = repository.findClosedDays(eventId);
		Map<LocalDate, List<EventDayRecord>> records = repository.findEventRecords(eventId).stream()
			.collect(Collectors.groupingBy(EventDayRecord::day));
		List<UUID> seated = eventQuery.seatedMemberIds(eventId);
		Set<LocalDate> startedDays = startedDaysOf(event, days, closedDays);
		Map<UUID, Long> presentDays = startedDays.stream()
			.flatMap(day -> records.getOrDefault(day, List.of()).stream())
			.filter(EventDayRecord::attended)
			.collect(Collectors.groupingBy(EventDayRecord::accountId, Collectors.counting()));
		return new EventAttendanceSummary(days.stream()
			.map(day -> tallyOf(day, closedDays.contains(day), seated, records.getOrDefault(day, List.of())))
			.toList(), startedDays.size(), presentDays, guestsCheckedIn(eventId));
	}

	private Set<LocalDate> startedDaysOf(EventAttendanceInfo event, List<LocalDate> days,
		Set<LocalDate> closedDays) {
		ClubAttendanceSettings settings = clubSettingsQuery.attendanceSettingsOf(event.clubId());
		Instant now = Instant.now(clock);
		return days.stream()
			.filter(day -> closedDays.contains(day)
				|| !now.isBefore(EventAttendanceService.opensAtOf(event, day, settings)))
			.collect(Collectors.toSet());
	}

	private static EventDayTally tallyOf(LocalDate day, boolean closed, List<UUID> seated,
		List<EventDayRecord> records) {
		Set<UUID> expected = new HashSet<>(closed ? List.of() : seated);
		records.forEach(record -> {
			if (record.extra()) {
				expected.remove(record.accountId());
			}
			else {
				expected.add(record.accountId());
			}
		});
		return new EventDayTally(day, closed, expected.size(), AttendanceStatisticsService.tallyOf(records.stream()
			.collect(Collectors.groupingBy(EventDayRecord::status, Collectors.counting()))));
	}

	private long guestsCheckedIn(UUID eventId) {
		Set<UUID> checkedIn = repository.findCheckedInRegistrations(eventId);
		return checkedIn.isEmpty() ? 0 : eventQuery.listGuestRegistrations(eventId).stream()
			.map(EventGuestSummary::registrationId)
			.filter(checkedIn::contains)
			.count();
	}

}
