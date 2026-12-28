package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.org.api.Permission;
import java.util.Set;
import java.util.UUID;

record RosterViewer(ClubMembershipPolicy club, UUID accountId, Set<Permission> permissions) {

	UUID clubId() {
		return club.clubId();
	}

	boolean has(Permission permission) {
		return permissions.contains(permission);
	}

	boolean is(UUID otherAccountId) {
		return accountId.equals(otherAccountId);
	}

}
