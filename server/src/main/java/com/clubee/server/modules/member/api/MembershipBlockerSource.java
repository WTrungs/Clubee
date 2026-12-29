package com.clubee.server.modules.member.api;

import java.util.List;
import java.util.UUID;

public interface MembershipBlockerSource {
    default List<LeaveBlocker> leaveBlockers(UUID clubId, UUID accountId) { return List.of(); }
    List<Blocker> resignBlockers(UUID clubId, UUID accountId);
    record Blocker(String kind, UUID refId, UUID clubId, String title) {}
    record LeaveBlocker(String code, String message) {}
}
