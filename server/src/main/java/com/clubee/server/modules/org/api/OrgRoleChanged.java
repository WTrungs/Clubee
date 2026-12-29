package com.clubee.server.modules.org.api;

import java.util.List;
import java.util.UUID;

public record OrgRoleChanged(UUID clubId, UUID actorId, UUID roleId, String roleName, List<UUID> recipients) {
	public OrgRoleChanged {
		recipients = List.copyOf(recipients);
	}
}
