package com.clubee.server.modules.contribution.service;

import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.org.api.Permission;
import java.util.Set;
import java.util.UUID;

record ContributionViewer(ClubSnapshot club, UUID accountId, Set<Permission> permissions) {

	UUID clubId() {
		return club.id();
	}

	boolean has(Permission permission) {
		return permissions.contains(permission);
	}

}
