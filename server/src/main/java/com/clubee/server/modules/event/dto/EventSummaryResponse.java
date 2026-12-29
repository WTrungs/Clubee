package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.UUID;

public record EventSummaryResponse(
		UUID id,
		UUID clubId,
		String name,
		String coverUrl,
		Instant startAt,
		Instant endAt,
		String format,
		String location,
		Integer capacity,
		int confirmedCount,
		int waitlistCount,
		Integer attendedCount,
		Instant registrationDeadline,
		boolean openToGuests,
		boolean publicActivity,
		String status,
		EventPersonRef lead,
		MyEventRegistrationResponse myRegistration,
		boolean actionRequired) {

}
