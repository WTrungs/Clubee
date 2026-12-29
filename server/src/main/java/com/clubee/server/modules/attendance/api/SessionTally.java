package com.clubee.server.modules.attendance.api;

import java.time.LocalDate;
import java.util.UUID;

public record SessionTally(UUID sessionId, String title, LocalDate date, UUID departmentId, boolean closed,
	AttendanceTally tally) {
}
