package com.clubee.server.modules.member.api;

import java.time.LocalDate;
import java.util.UUID;

public record MembershipHistoryView(UUID clubId, MemberStatus status, LocalDate joinedOn, LocalDate leftOn) {
}
