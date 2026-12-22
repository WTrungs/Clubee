package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.time.DayRange;
import com.clubee.server.modules.attendance.api.AttendanceStatistics;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.attendance.api.SessionTally;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.ActivityStatusCount;
import com.clubee.server.modules.attendance.repository.AttendanceStatisticsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AttendanceStatisticsService implements AttendanceStatistics {

	private final AttendanceStatisticsRepository repository;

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
				session.getStartAt().atZone(ClockConfig.ZONE).toLocalDate(),
				session.getScopeType() == SessionScopeType.CLUB, session.isAttendanceClosed(),
				tallyOf(counts.getOrDefault(session.getId(), Map.of()))))
			.toList();
	}

	private static AttendanceTally tallyOf(Map<AttendanceStatus, Long> counts) {
		return AttendanceTally.of(counts.getOrDefault(AttendanceStatus.PRESENT, 0L),
			counts.getOrDefault(AttendanceStatus.LATE, 0L), counts.getOrDefault(AttendanceStatus.EXCUSED, 0L),
			counts.getOrDefault(AttendanceStatus.ABSENT, 0L));
	}

}
