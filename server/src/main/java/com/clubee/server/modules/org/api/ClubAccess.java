package com.clubee.server.modules.org.api;

import java.time.LocalDate;
import java.util.UUID;

public interface ClubAccess {

	void initializeRoles(UUID clubId);

	PositionView assignFounder(UUID clubId, UUID accountId, LocalDate startOn, LocalDate endOn);

	AccessView accessOf(UUID clubId, UUID accountId);

}
