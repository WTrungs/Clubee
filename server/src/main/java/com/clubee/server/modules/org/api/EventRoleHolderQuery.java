package com.clubee.server.modules.org.api;

import java.util.List;
import java.util.UUID;

public interface EventRoleHolderQuery {
	List<EventRoleHolderView> findByClub(UUID clubId);
}
