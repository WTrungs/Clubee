package com.clubee.server.modules.attendance.dto;

import java.time.Instant;

public record SessionCancellationResponse(AttendancePersonRef by, Instant at, String reason) {
}
