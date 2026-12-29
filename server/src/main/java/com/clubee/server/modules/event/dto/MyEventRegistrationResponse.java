package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MyEventRegistrationResponse(
		UUID id,
		String status,
		Integer waitlistPosition,
		Instant registeredAt,
		Instant promotedAt,
		Instant reconfirmDeadline,
		Instant cancelDeadline,
		List<String> allowedActions) {

}
