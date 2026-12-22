package com.clubee.server.modules.attendance.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record EventAttendanceSummary(List<EventDayTally> days, long startedDays, Map<UUID, Long> presentDays,
	long guestsCheckedIn) {
}
