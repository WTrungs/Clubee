package com.clubee.server.modules.org.api;

import java.time.LocalDate;
import java.util.UUID;

public interface ClubAccess {

	PositionView assignFounder(UUID clubId, UUID accountId, LocalDate startOn, LocalDate endOn);

	AccessView accessOf(UUID clubId, UUID accountId);

}
