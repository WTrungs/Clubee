package com.clubee.server.modules.org.api;

import java.util.UUID;

public interface ClubPermissionQuery {

	ClubPermissionResult permissionsOf(UUID clubId, UUID accountId);

}
