package com.clubee.server.modules.member.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface MembershipOrgContext {
    Access inspect(UUID clubId, UUID viewerId, UUID accountId, UUID departmentId);
    Set<UUID> leaveManagers(UUID clubId);
    record Department(UUID id, String name) {}
    record Access(boolean canManage, boolean canDecide, boolean outranks, boolean seesPrivate, boolean seesContact,
            List<String> positionTitles, Department department) {}
}
