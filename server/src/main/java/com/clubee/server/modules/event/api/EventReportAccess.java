package com.clubee.server.modules.event.api;

import java.util.UUID;

public record EventReportAccess(UUID eventId, UUID clubId, String eventName, boolean leadOrBoard) {
}
