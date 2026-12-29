package com.clubee.server.modules.event.dto;

import java.util.UUID;

public record AddSubcommitteeMemberRequest(UUID userId, UUID coHostId) {
	public AddSubcommitteeMemberRequest(UUID userId) {
		this(userId, null);
	}

}
