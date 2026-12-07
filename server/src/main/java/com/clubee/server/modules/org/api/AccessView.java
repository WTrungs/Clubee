package com.clubee.server.modules.org.api;

import java.util.List;
import java.util.Set;

public record AccessView(Set<PositionRole> roles, List<String> positionTitles, Set<PermissionKey> clubPermissions) {

	public static final AccessView NONE = new AccessView(Set.of(), List.of(), Set.of());

	public AccessView {
		roles = Set.copyOf(roles);
		positionTitles = List.copyOf(positionTitles);
		clubPermissions = Set.copyOf(clubPermissions);
	}

	public boolean can(PermissionKey permission) {
		return clubPermissions.contains(permission);
	}

	public boolean isBoardMember() {
		return roles.stream().anyMatch(PositionRole.BOARD::contains);
	}

	public boolean isPresidency() {
		return roles.stream().anyMatch(PositionRole.PRESIDENCY::contains);
	}

}
