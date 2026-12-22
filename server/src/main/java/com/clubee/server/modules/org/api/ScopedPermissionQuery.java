package com.clubee.server.modules.org.api;

import java.util.UUID;

public interface ScopedPermissionQuery {
	ClubPermissionResult permissionsOf(UUID clubId, UUID accountId, String scopeType, UUID scopeId);
}
