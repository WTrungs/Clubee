package com.clubee.server.modules.org.api;

import java.time.LocalDate;
import java.util.UUID;

public record OrgPositionChanged(UUID clubId, UUID actorId, UUID recipientId, UUID eventId,
	String roleName, String action, LocalDate effectiveOn) {
}
