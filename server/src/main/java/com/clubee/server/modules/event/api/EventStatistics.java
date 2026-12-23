package com.clubee.server.modules.event.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface EventStatistics {

	List<EventStatusCount> statusCounts(UUID clubId, LocalDate from, LocalDate to);

	Map<UUID, String> namesOf(Collection<UUID> eventIds);

}
