package com.clubee.server.modules.term.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record HandoverChanged(UUID clubId, UUID handoverId, UUID actorId, String termName,
    String action, Map<String, Object> before, Map<String, Object> after, List<UUID> newBoardMembers) {
}
