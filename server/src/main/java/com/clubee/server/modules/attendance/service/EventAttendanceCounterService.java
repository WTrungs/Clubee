package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.repository.AttendanceStatisticsRepository;
import com.clubee.server.modules.attendance.repository.EventDayRecord;
import com.clubee.server.modules.event.api.EventAttendanceCounter;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventAttendanceCounterService implements EventAttendanceCounter {

	private final AttendanceStatisticsRepository repository;

	@Override
	@Transactional(readOnly = true)
	public int countAttendees(UUID eventId) {
		return Math.toIntExact(repository.findEventRecords(eventId).stream()
			.filter(EventDayRecord::attended)
			.map(EventDayRecord::accountId)
			.distinct()
			.count());
	}

}
