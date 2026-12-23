package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CoHostResponse(
		UUID id,
		CoHostClubRef club,
		String status,
		String message,
		EventPersonRef invitedBy,
		Instant invitedAt,
		Instant decidedAt,
		String decisionNote,
		Instant removedAt,
		String removeReason,
		int staffCount,
		List<String> allowedActions,
		long version) {

}
