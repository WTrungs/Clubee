package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import java.time.LocalDate;
import java.util.UUID;

public record EventHistoryRow(UUID id, UUID eventId, LocalDate day, AttendanceStatus status, AttendanceMethod method,
	boolean edited) {
}
