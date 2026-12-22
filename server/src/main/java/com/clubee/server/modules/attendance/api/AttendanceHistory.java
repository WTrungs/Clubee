package com.clubee.server.modules.attendance.api;

import java.util.List;

public record AttendanceHistory(AttendanceTally tally, List<AttendanceEntry> entries) {
}
