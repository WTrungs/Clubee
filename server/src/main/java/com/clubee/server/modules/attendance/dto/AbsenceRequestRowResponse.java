package com.clubee.server.modules.attendance.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AbsenceRequestRowResponse(
		UUID id,
		AttendancePersonRef requester,
		String status,
		String reason,
		Instant createdAt,
		AbsenceDecisionResponse decision,
		List<String> allowedActions,
		long version,
		boolean actionRequired) {
}
