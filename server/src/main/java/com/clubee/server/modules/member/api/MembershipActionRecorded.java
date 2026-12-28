package com.clubee.server.modules.member.api;

import java.util.UUID;

public record MembershipActionRecorded(UUID clubId, UUID actorId, UUID targetId, String action, String before,
        String after, String reason) {}
