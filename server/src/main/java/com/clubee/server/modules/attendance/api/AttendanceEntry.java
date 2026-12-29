package com.clubee.server.modules.attendance.api;

import java.time.LocalDate;
import java.util.UUID;

public record AttendanceEntry(UUID id, ActivityType activityType, UUID activityId, String title, LocalDate date,
	String status, String method, boolean edited) {
}
