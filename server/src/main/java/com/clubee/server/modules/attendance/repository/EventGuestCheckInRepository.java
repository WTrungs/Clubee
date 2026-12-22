package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.EventGuestCheckIn;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface EventGuestCheckInRepository extends Repository<EventGuestCheckIn, UUID> {

	EventGuestCheckIn save(EventGuestCheckIn checkIn);

	List<EventGuestCheckIn> findByEventIdAndDayDate(UUID eventId, LocalDate dayDate);

	Optional<EventGuestCheckIn> findByEventIdAndDayDateAndRegistrationId(
		UUID eventId, LocalDate dayDate, UUID registrationId);

}
