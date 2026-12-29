package com.clubee.server.modules.org.api;

import com.clubee.server.modules.member.api.MemberStatus;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public record ClubStanding(UUID clubId, MemberStatus status, Set<Permission> permissions) {

	public ClubStanding {
		permissions = Set.copyOf(permissions);
	}

	public boolean has(Permission permission) {
		return permissions.contains(permission);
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
