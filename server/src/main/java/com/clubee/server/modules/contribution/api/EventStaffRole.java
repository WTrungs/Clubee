package com.clubee.server.modules.contribution.api;

import java.util.UUID;

public record EventStaffRole(UUID accountId, EventRole role) {
}
