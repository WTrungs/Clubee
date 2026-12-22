package com.clubee.server.modules.attendance.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface AttendanceStatistics {

	List<SessionTally> startedSessions(UUID clubId, LocalDate from, LocalDate to);

}
