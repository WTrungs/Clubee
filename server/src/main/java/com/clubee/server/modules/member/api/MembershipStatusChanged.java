package com.clubee.server.modules.member.api;

import java.time.Instant;
import java.util.UUID;

public record MembershipStatusChanged(UUID clubId, UUID membershipId, UUID accountId, UUID actorId,
        MemberStatus fromStatus, MemberStatus toStatus, String reason, Instant at) {}
