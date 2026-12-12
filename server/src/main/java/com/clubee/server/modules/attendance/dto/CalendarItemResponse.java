package com.clubee.server.modules.attendance.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CalendarItemResponse(
		String type,
		UUID id,
		UUID clubId,
		String clubName,
		String title,
		Instant startAt,
		Instant endAt,
		String location,
		List<String> relations,
		boolean cancelled) {
}
