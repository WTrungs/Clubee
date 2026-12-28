package com.clubee.server.modules.org.api;

import com.clubee.server.common.exception.ErrorCode;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface StandingAppointments {

	Map<UUID, ErrorCode> blocksOf(UUID clubId, UUID actorId, Collection<UUID> positionIds);

	Set<UUID> candidatesFor(UUID clubId, UUID positionId);

	void appoint(UUID clubId, UUID positionId, UUID accountId, UUID actorId, String reason);

}
