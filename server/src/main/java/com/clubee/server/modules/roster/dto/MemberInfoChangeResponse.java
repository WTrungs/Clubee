package com.clubee.server.modules.roster.dto;

import java.time.Instant;

public record MemberInfoChangeResponse(Instant at, PersonRefResponse actor, String field, String from, String to) {
}
