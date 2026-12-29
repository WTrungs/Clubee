package com.clubee.server.modules.org.api;

import com.clubee.server.modules.member.api.MemberStatus;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public record ClubStanding(UUID clubId, MemberStatus status, Set<Permission> permissions,
	Map<UUID, Set<Permission>> departmentPermissions, UUID mainDepartmentId) {

	public ClubStanding {
		permissions = Set.copyOf(permissions);
		departmentPermissions = Map.copyOf(departmentPermissions);
	}

	public ClubStanding(UUID clubId, MemberStatus status, Set<Permission> permissions) {
		this(clubId, status, permissions, Map.of(), null);
	}

	public boolean has(Permission permission) {
		return permissions.contains(permission);
	}

	public boolean has(Permission permission, UUID departmentId) {
		return has(permission) || departmentId != null
			&& departmentPermissions.getOrDefault(departmentId, Set.of()).contains(permission);
	}

	public Set<UUID> departmentsWith(Permission permission) {
		return departmentPermissions.entrySet().stream()
			.filter(department -> department.getValue().contains(permission))
			.map(Map.Entry::getKey)
			.collect(Collectors.toSet());
	}

	public boolean working() {
		return MemberStatus.WORKING.contains(status);
	}

	public static Set<UUID> clubsWhere(Collection<ClubStanding> standings, Predicate<ClubStanding> matches) {
		return standings.stream().filter(matches).map(ClubStanding::clubId).collect(Collectors.toSet());
	}

	public static Set<UUID> clubsHolding(Collection<ClubStanding> standings, Permission permission) {
		return clubsWhere(standings, standing -> standing.has(permission));
	}

}
