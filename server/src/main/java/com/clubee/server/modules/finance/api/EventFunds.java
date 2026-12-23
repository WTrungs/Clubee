package com.clubee.server.modules.finance.api;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface EventFunds {

	void ensure(UUID clubId, UUID eventId);

	Optional<EventFundState> find(UUID eventId);

	Set<UUID> unsettledEventIds(UUID clubId);

}
