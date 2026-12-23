package com.clubee.server.modules.org.api;

import java.util.UUID;

public record AuditEntry(UUID clubId, UUID actorId, String action, String targetType, UUID targetId, String reason,
		String beforeValue, String afterValue) {
}
