package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SharedEventResponse(
		UUID id,
		SharedEventRef event,
		String status,
		String message,
		EventPersonRef invitedBy,
		Instant invitedAt,
		EventPersonRef decidedBy,
		Instant decidedAt,
		String decisionNote,
		Instant removedAt,
		String removeReason,
		int staffCount,
		List<String> allowedActions,
		long version,
		boolean actionRequired) {

	public record SharedEventRef(
			UUID id,
			String name,
			UUID clubId,
			String clubName,
			Instant startAt,
			Instant endAt,
			String status) {

	}

}
