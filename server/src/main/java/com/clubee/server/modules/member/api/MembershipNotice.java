package com.clubee.server.modules.member.api;

import java.util.Set;
import java.util.UUID;

public record MembershipNotice(UUID clubId, UUID actorId, Set<UUID> recipients, String title, String body) {
    public MembershipNotice {
        recipients = Set.copyOf(recipients);
    }
}
