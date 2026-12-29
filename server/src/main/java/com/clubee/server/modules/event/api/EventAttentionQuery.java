package com.clubee.server.modules.event.api;

import com.clubee.server.modules.org.api.ClubStanding;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface EventAttentionQuery {

	Map<UUID, EventAttention> countFor(Collection<ClubStanding> runningClubs);

}
