package com.clubee.server.modules.org.api;

import java.util.UUID;

public record EventPosition(UUID id, UUID clubId, PositionRole role, UUID eventId, UUID scopeId) {
}
