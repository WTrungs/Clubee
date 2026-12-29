package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.UUID;

public record CreateEventRequest(
		String name,
		String description,
		Instant startAt,
		Instant endAt,
		String format,
		String location,
		String onlineUrl,
		Integer capacity,
		Instant registrationDeadline,
		Boolean openToGuests,
		Boolean publicActivity,
		UUID leadUserId) {

	public CreateEventRequest {
		name = name == null ? "" : name.strip();
		description = description == null ? "" : description.strip();
		format = format == null ? "" : format.strip();
		location = location == null ? "" : location.strip();
		onlineUrl = onlineUrl == null || onlineUrl.isBlank() ? null : onlineUrl.strip();
	}

}
