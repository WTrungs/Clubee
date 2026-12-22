package com.clubee.server.modules.event.dto;

import com.clubee.server.modules.event.entity.CoHostStatus;
import com.clubee.server.modules.event.entity.EventStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SharedEventResponse(UUID id, EventRef event, CoHostStatus status, String message,
		EventPersonRef invitedBy, Instant invitedAt, EventPersonRef decidedBy, Instant decidedAt,
		String decisionNote, Instant removedAt, String removeReason, long staffCount,
		List<String> allowedActions, long version, boolean actionRequired) {
	public record EventRef(UUID id, String name, UUID clubId, String clubName, Instant startAt,
			Instant endAt, EventStatus status) {
	}
}
