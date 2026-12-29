package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GuestPassResponse(
		String code,
		String fullName,
		String emailHint,
		String phoneHint,
		String status,
		Integer waitlistPosition,
		Instant registeredAt,
		Instant cancelledAt,
		List<String> checkedInDays,
		GuestPassEventRef event,
		List<String> allowedActions) {

	public record GuestPassEventRef(
			UUID id,
			String name,
			String clubName,
			Instant startAt,
			Instant endAt,
			String format,
			String location) {
	}

}
