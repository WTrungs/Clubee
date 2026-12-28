package com.clubee.server.modules.member.api;

import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;
import java.util.UUID;

public record MembershipStatusEntry(UUID id, UUID membershipId, Instant at, PersonName person, PersonName actor,
	MemberStatus from, MemberStatus to, String reason) {
}
