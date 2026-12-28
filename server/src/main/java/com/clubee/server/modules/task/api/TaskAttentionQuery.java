package com.clubee.server.modules.task.api;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface TaskAttentionQuery {

	Map<UUID, TaskAttention> countFor(UUID accountId, Set<UUID> memberClubIds);

}
