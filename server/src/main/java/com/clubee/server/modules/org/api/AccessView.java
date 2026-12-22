package com.clubee.server.modules.org.api;

import java.util.List;
import java.util.Set;

public record AccessView(Set<PositionRole> roles, List<String> positionTitles, Set<PermissionKey> clubPermissions,
		Set<String> permissionCodes) {

	public static final AccessView NONE = new AccessView(Set.of(), List.of(), Set.of());

	public AccessView(Set<PositionRole> roles, List<String> positionTitles, Set<PermissionKey> clubPermissions) {
		this(roles, positionTitles, clubPermissions, clubPermissions.stream().flatMap(permission -> permission.codes().stream())
			.collect(java.util.stream.Collectors.toSet()));
	}

	public AccessView {
		roles = Set.copyOf(roles);
		positionTitles = List.copyOf(positionTitles);
		clubPermissions = Set.copyOf(clubPermissions);
		permissionCodes = Set.copyOf(permissionCodes);
	}

	public boolean can(PermissionKey permission) {
		return clubPermissions.contains(permission);
	}

	public boolean canCode(String code) {
		return permissionCodes.contains(code);
	}

	public boolean isBoardMember() {
		return roles.stream().anyMatch(PositionRole.BOARD::contains);
	}

	public boolean isPresidency() {
		return roles.stream().anyMatch(PositionRole.PRESIDENCY::contains);
	}

}
