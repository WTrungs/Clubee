package com.clubee.server.modules.attendance.api;

import com.clubee.server.modules.org.api.ClubStanding;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface SessionAttentionQuery {

	Map<UUID, Integer> countFor(UUID accountId, Collection<ClubStanding> runningClubs);

}
