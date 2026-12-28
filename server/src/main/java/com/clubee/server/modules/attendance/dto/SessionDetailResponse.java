package com.clubee.server.modules.attendance.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SessionDetailResponse(
		UUID id,
		UUID clubId,
		String title,
		SessionScopeResponse scope,
		Instant startAt,
		Instant endAt,
		String location,
		Integer capacity,
		Instant registrationDeadline,
		boolean attendanceClosed,
		SessionSeriesInfoResponse series,
		boolean cancelled,
		int actionCount,
		String description,
		AttendancePersonRef creator,
		Instant createdAt,
		List<String> allowedActions,
		SessionCancellationResponse cancellation,
		SessionSeatsResponse seats,
		MySessionRegistrationResponse myRegistration,
		MyAbsenceRequestResponse myAbsenceRequest,
		Integer pendingAbsenceCount,
		long version) {
}
