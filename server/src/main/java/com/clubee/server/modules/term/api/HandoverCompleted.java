package com.clubee.server.modules.term.api;

import java.util.List;
import java.util.UUID;

public record HandoverCompleted(UUID clubId, UUID termId, UUID actorId, String termName,
    List<UUID> members, List<UUID> appointees, List<Lead> leads) {
    public record Lead(UUID eventId, UUID previous, UUID next) {}
}
