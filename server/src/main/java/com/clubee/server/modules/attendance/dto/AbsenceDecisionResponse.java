package com.clubee.server.modules.attendance.dto;

import java.time.Instant;

public record AbsenceDecisionResponse(AttendancePersonRef by, Instant at, String note) {
}
