package com.clubee.server.modules.org.api;

import java.util.UUID;

public record EventRoleScope(UUID eventId, boolean active, String name, UUID scopeId) {
	public EventRoleScope(UUID eventId, boolean active, String name) {
		this(eventId, active, name, eventId);
	}
}
