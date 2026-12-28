package com.clubee.server.modules.account.api;

import java.util.UUID;

public record StaffEventSummary(UUID eventId, String eventName, UUID clubId, String clubName, String roleTitle) {
}
