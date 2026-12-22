package com.clubee.server.modules.audit.dto;

import com.clubee.server.modules.audit.api.AuditObjectType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditLogEntryResponse(UUID id, Instant at, PersonRefResponse actor, String action,
	AuditObjectType objectType, String objectId, String objectLabel, Map<String, Object> before,
	Map<String, Object> after, String reason, Map<String, Object> names) {
}
