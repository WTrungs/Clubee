package com.clubee.server.modules.attendance.dto;

import java.time.Instant;
import java.util.UUID;

public record SessionRegistrationRowResponse(
		UUID id,
		AttendancePersonRef attendee,
		String status,
		Integer waitlistPosition,
		Instant registeredAt,
		Instant promotedAt) {
}
