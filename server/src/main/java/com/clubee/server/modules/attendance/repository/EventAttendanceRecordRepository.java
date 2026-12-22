package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.EventAttendanceRecord;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface EventAttendanceRecordRepository extends Repository<EventAttendanceRecord, UUID> {

	EventAttendanceRecord save(EventAttendanceRecord record);

	EventAttendanceRecord saveAndFlush(EventAttendanceRecord record);

	List<EventAttendanceRecord> findByEventIdAndDayDate(UUID eventId, LocalDate dayDate);

	Optional<EventAttendanceRecord> findByEventIdAndDayDateAndAccountId(
		UUID eventId, LocalDate dayDate, UUID accountId);

}
