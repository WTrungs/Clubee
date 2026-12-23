package com.clubee.server.modules.finance.api;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface EventFundSource {

	List<FundEvent> find(Collection<UUID> eventIds);

	EventFundAccess accessOf(UUID clubId, UUID accountId);

	List<UUID> coHostClubIdsOf(UUID eventId);

}
