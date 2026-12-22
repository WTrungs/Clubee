package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import java.time.Instant;
import java.util.UUID;

public record SessionHistoryRow(UUID id, UUID sessionId, String title, Instant startAt, AttendanceStatus status,
	AttendanceMethod method, boolean edited) {
}
