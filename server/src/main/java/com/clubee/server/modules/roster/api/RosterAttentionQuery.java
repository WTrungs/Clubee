package com.clubee.server.modules.roster.api;

import com.clubee.server.modules.org.api.ClubStanding;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface RosterAttentionQuery {

	Map<UUID, RosterAttention> countFor(UUID accountId, Collection<ClubStanding> runningClubs);

}
