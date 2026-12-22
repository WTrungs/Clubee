package com.clubee.server.modules.attendance.api;

import java.time.LocalDate;

public record EventDayTally(LocalDate day, boolean closed, long expected, AttendanceTally tally) {
}
