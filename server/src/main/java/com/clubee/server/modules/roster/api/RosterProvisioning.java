package com.clubee.server.modules.roster.api;

import java.util.UUID;

public interface RosterProvisioning {

	void createLeaveRequestIfMissing(UUID clubId, UUID accountId, String reason);
}
