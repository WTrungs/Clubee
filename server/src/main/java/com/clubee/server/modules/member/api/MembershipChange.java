package com.clubee.server.modules.member.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public record MembershipChange(UUID actorId, String reason, Instant at, LocalDate on) {

	public MembershipChange {
		Objects.requireNonNull(actorId, "actorId");
		Objects.requireNonNull(at, "at");
		Objects.requireNonNull(on, "on");
	}

}
