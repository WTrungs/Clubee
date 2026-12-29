package com.clubee.server.modules.org.api;

import java.util.UUID;

public record EventRoleHolderView(PositionRole role, UUID accountId, UUID eventId, UUID subcommitteeId) {
	public EventRoleHolderView(PositionRole role, UUID accountId) {
		this(role, accountId, null, null);
	}
}
