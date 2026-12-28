package com.clubee.server.modules.finance.api;

import com.clubee.server.modules.org.api.ClubStanding;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface FinanceAttentionQuery {

	Map<UUID, FinanceAttention> countFor(UUID accountId, Collection<ClubStanding> runningClubs);

}
