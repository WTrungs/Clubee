package com.clubee.server.modules.contribution.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ContributionLedger {

	void recordAttendance(ActivityRef activity, LocalDate day, Map<UUID, AttendanceMark> marks, Instant closedAt);

	void recordAttendanceEdit(ActivityRef activity, LocalDate day, UUID accountId, AttendanceMark from,
		AttendanceMark to, Instant closedAt, Instant at);

	void recordTaskDone(ActivityRef task, UUID ownerId, Instant dueAt, Instant doneAt);

	void recordEventRoles(ActivityRef event, List<EventStaffRole> staff, Instant at);

}
