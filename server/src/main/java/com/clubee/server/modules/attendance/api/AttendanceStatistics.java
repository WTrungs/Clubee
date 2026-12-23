package com.clubee.server.modules.attendance.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface AttendanceStatistics {

	List<SessionTally> startedSessions(UUID clubId, LocalDate from, LocalDate to);

	AttendanceTally tallyOf(UUID clubId, UUID accountId, LocalDate from, LocalDate to);

	Map<UUID, AttendanceTally> talliesOf(UUID clubId, Collection<UUID> accountIds, LocalDate from, LocalDate to);

	AttendanceHistory historyOf(UUID clubId, UUID accountId, LocalDate from, LocalDate to);

}
