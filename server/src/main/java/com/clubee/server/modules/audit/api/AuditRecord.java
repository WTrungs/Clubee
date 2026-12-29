package com.clubee.server.modules.audit.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record AuditRecord(UUID clubId, UUID actorId, String action, AuditObjectType objectType, String objectId,
	String objectLabel, Map<String, Object> before, Map<String, Object> after, String reason) {

	public AuditRecord {
		Objects.requireNonNull(actorId, "actorId");
		Objects.requireNonNull(action, "action");
		Objects.requireNonNull(objectType, "objectType");
		Objects.requireNonNull(objectId, "objectId");
		Objects.requireNonNull(objectLabel, "objectLabel");
		before = copyOf(before);
		after = copyOf(after);
	}

	private static Map<String, Object> copyOf(Map<String, Object> values) {
		return values == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(values));
	}

}
