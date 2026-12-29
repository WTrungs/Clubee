package com.clubee.server.modules.org.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ClubAccess {

	void initializeRoles(UUID clubId);

	PositionView assignFounder(UUID clubId, UUID accountId, LocalDate startOn, LocalDate endOn);

	AccessView accessOf(UUID clubId, UUID accountId);

	List<ClubStanding> standingsOf(UUID accountId);

	Optional<ClubStanding> standingOf(UUID clubId, UUID accountId);

	boolean can(UUID clubId, UUID accountId, Permission permission, AccessScope scope);

	boolean canAnywhere(UUID clubId, UUID accountId, Permission permission, Set<PositionRole> roles);

	Set<Permission> permissionsAt(UUID clubId, UUID accountId, AccessScope scope);

	Set<Permission> permissionsAnywhere(UUID clubId, UUID accountId, Set<PositionRole> roles);

	Set<UUID> holdersOf(UUID clubId, Permission permission, AccessScope scope);

}
