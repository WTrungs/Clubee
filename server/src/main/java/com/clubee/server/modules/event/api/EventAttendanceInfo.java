package com.clubee.server.modules.event.api;

import java.time.Instant;
import java.util.UUID;

public record EventAttendanceInfo(
		UUID id,
		UUID clubId,
		String clubName,
		String name,
		Instant startAt,
		Instant endAt,
		String location,
		String status,
		boolean closed,
		boolean cancelled,
		boolean availableForAttendance,
		UUID leadAccountId) {

}
