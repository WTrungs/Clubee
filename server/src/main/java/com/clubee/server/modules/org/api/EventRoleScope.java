package com.clubee.server.modules.org.api;

import java.util.UUID;

public record EventRoleScope(UUID eventId, boolean active, String name) {
}
