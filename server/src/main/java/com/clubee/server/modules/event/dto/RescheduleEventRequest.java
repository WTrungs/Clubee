package com.clubee.server.modules.event.dto;

import java.time.Instant;

public record RescheduleEventRequest(
		Instant startAt,
		Instant endAt,
		Instant registrationDeadline,
		String reason,
		Long version) {

	public RescheduleEventRequest {
		reason = reason == null ? "" : reason.strip();
	}

}
