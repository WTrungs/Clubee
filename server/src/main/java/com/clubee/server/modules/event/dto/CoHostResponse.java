package com.clubee.server.modules.event.dto;

import com.clubee.server.modules.event.entity.CoHostStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CoHostResponse(UUID id, CoHostClubRef club, CoHostStatus status, String message,
		EventPersonRef invitedBy, Instant invitedAt, Instant decidedAt, String decisionNote,
		Instant removedAt, String removeReason, long staffCount, List<String> allowedActions, long version) {
}
