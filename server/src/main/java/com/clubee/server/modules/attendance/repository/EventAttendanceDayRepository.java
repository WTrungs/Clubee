package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.EventAttendanceDay;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface EventAttendanceDayRepository extends Repository<EventAttendanceDay, UUID> {

	EventAttendanceDay save(EventAttendanceDay day);

	EventAttendanceDay saveAndFlush(EventAttendanceDay day);

	@Modifying
	@Query(value = """
		INSERT INTO event_attendance_day (id, event_id, club_id, day_date, sheet_version, created_at, updated_at, version)
		VALUES (:id, :eventId, :clubId, :dayDate, 0, :now, :now, 0)
		ON CONFLICT (event_id, day_date) DO NOTHING
		""", nativeQuery = true)
	void insertIfAbsent(
		@Param("id") UUID id,
		@Param("eventId") UUID eventId,
		@Param("clubId") UUID clubId,
		@Param("dayDate") LocalDate dayDate,
		@Param("now") Instant now);

	Optional<EventAttendanceDay> findByEventIdAndDayDate(UUID eventId, LocalDate dayDate);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT d FROM EventAttendanceDay d WHERE d.eventId = :eventId AND d.dayDate = :dayDate")
	Optional<EventAttendanceDay> findByEventIdAndDayDateForUpdate(
		@Param("eventId") UUID eventId, @Param("dayDate") LocalDate dayDate);

}
