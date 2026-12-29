package com.clubee.server.modules.attendance.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public interface AttendanceProvisioning {

	UUID createSessionIfMissing(SeedSession spec);

	void addSessionRegistrationIfMissing(UUID sessionId, UUID clubId, UUID accountId, String status,
		Instant registeredAt, Instant cancelledAt);

	void addAbsenceRequestIfMissing(UUID sessionId, UUID clubId, UUID accountId, String reason, String status,
		UUID decidedBy, Instant decidedAt, String decisionNote);

	UUID addSessionAttendanceIfMissing(UUID sessionId, UUID clubId, UUID accountId, String status, String method,
		Instant recordedAt, UUID recordedBy, boolean extra);

	void addSessionAttendanceChangeIfMissing(UUID recordId, UUID changedBy, Instant changedAt, String fromStatus,
		String toStatus, String reason);

	void ensureEventAttendanceDay(UUID eventId, UUID clubId, LocalDate dayDate, UUID closedBy, Instant closedAt);

	void addEventAttendanceRecordIfMissing(UUID eventId, UUID clubId, LocalDate dayDate, UUID accountId, String status,
		String method, boolean extra, UUID recordedBy, Instant recordedAt);

	void addEventGuestCheckInIfMissing(UUID eventId, UUID clubId, LocalDate dayDate, UUID registrationId,
		UUID checkedInBy, Instant checkedInAt);

	record SeedSession(
		UUID clubId,
		String scopeType,
		UUID departmentId,
		String title,
		String description,
		Instant startAt,
		Instant endAt,
		String location,
		Integer capacity,
		Instant registrationDeadline,
		UUID createdBy,
		UUID closedBy,
		Instant closedAt) {
	}

}
