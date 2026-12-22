package com.clubee.server.modules.club.api;

import java.time.Instant;
import java.util.UUID;

public record OpenEvent(
		UUID id,
		UUID clubId,
		String name,
		Instant startAt,
		Instant endAt,
		String format,
		String location,
		Integer capacity,
		Integer seatsLeft,
		Instant registrationDeadline) implements OpenActivity {

	@Override
	public Instant deadline() {
		return registrationDeadline == null ? startAt : registrationDeadline;
	}

}
