package com.clubee.server.modules.asset.api;

import com.clubee.server.modules.org.api.ClubStanding;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface LoanAttentionQuery {

	Map<UUID, Integer> countFor(Collection<ClubStanding> runningClubs);

}
