package com.clubee.server.modules.audit.api;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface AuditProvisioning {

	void recordIfMissing(Instant occurredAt, UUID actorId, String actorName, UUID clubId, String action,
		AuditObjectType objectType, String objectId, String objectLabel, Map<String, Object> before,
		Map<String, Object> after, String reason);

}
