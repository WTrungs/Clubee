package com.clubee.server.modules.attendance.dto;

import java.time.Instant;
import java.util.UUID;

public record CreateSessionSeriesRequest(
		String scopeType,
		UUID departmentId,
		String title,
		String description,
		Instant startAt,
		Instant endAt,
		String location,
		Integer capacity,
		Instant registrationDeadline,
		RecurrenceInput recurrence) {

	public CreateSessionSeriesRequest {
		scopeType = scopeType == null ? "" : scopeType.strip();
		title = title == null ? "" : title.strip();
		description = description == null ? "" : description.strip();
		location = location == null ? "" : location.strip();
	}

}
