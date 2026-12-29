package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.repository.AttendanceStatisticsRepository;
import com.clubee.server.modules.attendance.repository.EventDayRecord;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventAttendanceCounterServiceTest {

	@Test
	void countsEachAttendingMemberOnceAcrossEventDays() {
		var repository = mock(AttendanceStatisticsRepository.class);
		var counter = new EventAttendanceCounterService(repository);
		var eventId = UUID.randomUUID();
		var firstMember = UUID.randomUUID();
		var secondMember = UUID.randomUUID();
		var day = LocalDate.of(2026, 11, 10);
		when(repository.findEventRecords(eventId)).thenReturn(List.of(
			new EventDayRecord(firstMember, day, AttendanceStatus.PRESENT, false),
			new EventDayRecord(firstMember, day.plusDays(1), AttendanceStatus.LATE, false),
			new EventDayRecord(secondMember, day, AttendanceStatus.LATE, true),
			new EventDayRecord(UUID.randomUUID(), day, AttendanceStatus.EXCUSED, false),
			new EventDayRecord(UUID.randomUUID(), day, AttendanceStatus.ABSENT, false)));

		assertThat(counter.countAttendees(eventId)).isEqualTo(2);
	}

}
