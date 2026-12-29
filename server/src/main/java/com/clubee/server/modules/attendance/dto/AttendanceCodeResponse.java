package com.clubee.server.modules.attendance.dto;

import java.time.Instant;

public record AttendanceCodeResponse(String day, String payload, Instant expiresAt, int refreshSeconds) {
}
