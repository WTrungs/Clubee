package com.clubee.server.modules.event.api;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface EventCalendarQuery {

	List<EventCalendarEntry> findMyEvents(UUID accountId, Set<UUID> memberClubIds, Instant from, Instant to);

}
