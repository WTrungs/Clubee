package com.clubee.server.modules.finance.api;

import java.util.Set;
import java.util.UUID;

public record EventFundAccess(Set<UUID> ledEventIds, Set<UUID> visibleEventIds) {

	public static final EventFundAccess NONE = new EventFundAccess(Set.of(), Set.of());

	public EventFundAccess {
		ledEventIds = Set.copyOf(ledEventIds);
		visibleEventIds = Set.copyOf(visibleEventIds);
	}

}
