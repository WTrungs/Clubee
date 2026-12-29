package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.UUID;

public record EventRegistrationRowResponse(
		UUID id,
		EventPersonRef attendee,
		boolean guest,
		String status,
		Integer waitlistPosition,
		Instant registeredAt,
		Instant promotedAt,
		String studentId) {

}
