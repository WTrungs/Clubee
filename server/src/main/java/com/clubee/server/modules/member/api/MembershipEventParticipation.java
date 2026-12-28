package com.clubee.server.modules.member.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface MembershipEventParticipation {
    List<Participation> coHostedEvents(UUID sourceClubId, UUID accountId);
    record Participation(UUID hostClubId, UUID eventId, Set<UUID> subcommitteeIds) {}
}
