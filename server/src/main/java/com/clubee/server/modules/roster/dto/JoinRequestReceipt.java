package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.member.api.MemberStatus;
import java.time.Instant;
import java.util.UUID;

public record JoinRequestReceipt(UUID membershipId, MemberStatus status, Instant requestedAt) {
}
