package com.clubee.server.modules.term.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface HandoverAttentionQuery {

	Map<UUID, Integer> countFor(UUID accountId, Collection<UUID> activeClubIds);

}
