package com.clubee.server.modules.term.api;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface HandoverEventContext {
    Map<UUID, FundEventRef> fundEvents(UUID clubId, Set<UUID> eventIds);
    record FundEventRef(String name, Instant startAt) {
    }
}
