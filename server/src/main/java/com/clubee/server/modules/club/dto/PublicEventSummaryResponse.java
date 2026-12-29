package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.api.OpenEvent;
import com.clubee.server.modules.club.entity.Club;
import java.time.Instant;

public record PublicEventSummaryResponse(
		String id,
		String clubId,
		String clubName,
		String name,
		Instant startAt,
		Instant endAt,
		String format,
		String location,
		Integer capacity,
		Integer seatsLeft,
		Instant registrationDeadline) {

	public static PublicEventSummaryResponse from(Club club, OpenEvent event) {
		return new PublicEventSummaryResponse(event.id().toString(), club.getId().toString(), club.getName(),
			event.name(), event.startAt(), event.endAt(), event.format(), Texts.trimToNull(event.location()),
			event.capacity(), event.seatsLeft(), event.registrationDeadline());
	}

}
