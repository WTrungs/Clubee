package com.clubee.server.modules.attendance.dto;

import java.time.Instant;
import java.util.UUID;

public record SessionSummaryResponse(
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
		int actionCount) {
}
