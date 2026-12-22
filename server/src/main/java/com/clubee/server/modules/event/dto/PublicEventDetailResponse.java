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
		String coverUrl,
		Instant startAt,
		Instant endAt,
		String format,
		String location,
		String onlineUrl,
		Integer capacity,
		Integer seatsLeft,
		int confirmedCount,
		int waitlistCount,
		Instant registrationDeadline,
		String status,
		boolean registrationOpen) {

}
