package com.clubee.server.modules.event.api;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface SessionParticipation {

	List<SessionSlot> overlapping(Set<UUID> accountIds, Instant from, Instant to);

}
