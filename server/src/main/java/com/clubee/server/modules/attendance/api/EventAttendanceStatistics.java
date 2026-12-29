package com.clubee.server.modules.attendance.api;

import java.util.UUID;

public interface EventAttendanceStatistics {

	EventAttendanceSummary summaryOf(UUID clubId, UUID eventId);

}
