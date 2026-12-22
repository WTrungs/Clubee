package com.clubee.server.modules.org.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventRoleHolderQuery {
	List<EventRoleHolderView> findByClub(UUID clubId);
	Optional<EventRoleScope> findScope(UUID clubId, String scopeType, UUID scopeId);
}
