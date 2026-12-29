package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.UUID;

public record PublicEventDetailResponse(
		UUID id,
		UUID clubId,
		String clubName,
		String clubShortName,
		String clubLogoUrl,
		String name,
		String description,
		Instant startAt,
		Instant endAt,
		String format,
		String location,
		Integer capacity,
		Integer seatsLeft,
		Instant registrationDeadline,
		boolean registrationOpen) {

}
