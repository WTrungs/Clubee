package com.clubee.server.modules.attendance.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MySessionRegistrationResponse(
		UUID id,
		String status,
		Integer waitlistPosition,
		Instant registeredAt,
		Instant promotedAt,
		Instant cancelDeadline,
		List<String> allowedActions) {
}
