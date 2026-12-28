package com.clubee.server.modules.recruitment.api;

import com.clubee.server.modules.org.api.ClubStanding;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface ApplicationAttentionQuery {

	Map<UUID, Integer> countFor(Collection<ClubStanding> runningClubs);

}
