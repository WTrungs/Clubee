package com.clubee.server.modules.event.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EventCalendarEntry(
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
