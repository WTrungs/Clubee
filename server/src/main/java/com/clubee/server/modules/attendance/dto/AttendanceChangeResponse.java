package com.clubee.server.modules.attendance.dto;

import java.time.Instant;

public record AttendanceChangeResponse(
		AttendancePersonRef by,
		Instant at,
		String from,
		String to,
		String reason) {

}
