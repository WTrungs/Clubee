package com.clubee.server.modules.attendance.dto;

import java.time.Instant;

public record AttendanceCheckInResponse(
		AttendanceActivityRefResponse activity,
		String clubName,
		String day,
		String status,
		Instant recordedAt,
		boolean alreadyRecorded) {
}
