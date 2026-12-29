package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.time.DayRange;
import com.clubee.server.modules.attendance.api.ActivityType;
import com.clubee.server.modules.attendance.api.AttendanceEntry;
import com.clubee.server.modules.attendance.api.AttendanceHistory;
import com.clubee.server.modules.attendance.api.AttendanceStatistics;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.attendance.api.SessionTally;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.ActivityStatusCount;
import com.clubee.server.modules.attendance.repository.AttendanceStatisticsRepository;
import com.clubee.server.modules.attendance.repository.EventHistoryRow;
import com.clubee.server.modules.attendance.repository.StatusCount;
import com.clubee.server.modules.event.api.EventStatistics;
import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AttendanceStatisticsService implements AttendanceStatistics {

	private final AttendanceStatisticsRepository repository;

	private final EventStatistics eventStatistics;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<SessionTally> startedSessions(UUID clubId, LocalDate from, LocalDate to) {
		DayRange range = DayRange.of(from, to);
		List<Session> sessions = repository.findStartedSessions(clubId, range.start(), range.end(), Instant.now(clock));
		if (sessions.isEmpty()) {
			return List.of();
		}
		Map<UUID, Map<AttendanceStatus, Long>> counts = repository
			.countBySession(sessions.stream().map(Session::getId).toList()).stream()
			.collect(Collectors.groupingBy(ActivityStatusCount::activityId,
				Collectors.toMap(ActivityStatusCount::status, ActivityStatusCount::count)));
		return sessions.stream()
			.map(session -> new SessionTally(session.getId(), session.getTitle(),
				dayOf(session.getStartAt()),
				session.getScopeType() == SessionScopeType.CLUB, session.isAttendanceClosed(),
				tallyOf(counts.getOrDefault(session.getId(), Map.of()))))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public AttendanceTally tallyOf(UUID clubId, UUID accountId, LocalDate from, LocalDate to) {
		return talliesOf(clubId, List.of(accountId), from, to).get(accountId);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, AttendanceTally> talliesOf(UUID clubId, Collection<UUID> accountIds, LocalDate from,
		LocalDate to) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		DayRange range = DayRange.of(from, to);
		Map<UUID, Map<AttendanceStatus, Long>> counts = Stream.concat(
			repository.countSessionStatuses(clubId, accountIds, range.start(), range.end()).stream(),
			repository.countEventStatuses(clubId, accountIds, from, to).stream())
			.collect(Collectors.groupingBy(StatusCount::accountId,
				Collectors.toMap(StatusCount::status, StatusCount::count, Long::sum)));
		return accountIds.stream().distinct().collect(Collectors.toMap(Function.identity(),
			accountId -> tallyOf(counts.getOrDefault(accountId, Map.of()))));
	}

	@Override
	@Transactional(readOnly = true)
	public AttendanceHistory historyOf(UUID clubId, UUID accountId, LocalDate from, LocalDate to) {
		DayRange range = DayRange.of(from, to);
		List<EventHistoryRow> eventRows = repository.findEventHistory(clubId, accountId, from, to);
		Map<UUID, String> eventNames = eventStatistics
			.namesOf(eventRows.stream().map(EventHistoryRow::eventId).distinct().toList());
		Collator collator = Collator.getInstance(Locale.of("vi"));
		List<AttendanceEntry> entries = Stream.concat(
			repository.findSessionHistory(clubId, accountId, range.start(), range.end()).stream()
				.map(row -> new AttendanceEntry(row.id(), ActivityType.SESSION, row.sessionId(), row.title(),
					dayOf(row.startAt()), row.status().name(), row.method().name(), row.edited())),
			eventRows.stream()
				.map(row -> new AttendanceEntry(row.id(), ActivityType.EVENT, row.eventId(),
					eventNames.get(row.eventId()), row.day(), row.status().name(), row.method().name(),
					row.edited())))
			.sorted(Comparator.comparing(AttendanceEntry::date).reversed()
				.thenComparing(AttendanceEntry::title, collator)
				.thenComparing(AttendanceEntry::id))
			.toList();
		return new AttendanceHistory(tallyOf(entries.stream().collect(Collectors.groupingBy(
			entry -> AttendanceStatus.valueOf(entry.status()), Collectors.counting()))), entries);
	}

	private static LocalDate dayOf(Instant at) {
		return at.atZone(ClockConfig.ZONE).toLocalDate();
	}

	static AttendanceTally tallyOf(Map<AttendanceStatus, Long> counts) {
		return AttendanceTally.of(counts.getOrDefault(AttendanceStatus.PRESENT, 0L),
			counts.getOrDefault(AttendanceStatus.LATE, 0L), counts.getOrDefault(AttendanceStatus.EXCUSED, 0L),
			counts.getOrDefault(AttendanceStatus.ABSENT, 0L));
	}

}
