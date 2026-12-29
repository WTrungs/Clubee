package com.clubee.server.modules.org.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

public interface StandingPositions {

	List<StandingPosition> findOpen(UUID clubId);

	OptionalInt authorityOf(UUID clubId, UUID accountId, Permission permission);

	OptionalInt levelOf(UUID clubId, UUID accountId);

	boolean assignable(UUID clubId);

	List<EventPosition> openEventPositionsOf(UUID clubId, UUID accountId);

	Map<UUID, PositionInfo> describe(Collection<UUID> clubIds, Collection<UUID> positionIds);

	boolean administers(UUID clubId, UUID accountId);

	void revokeAll(UUID clubId, UUID accountId, UUID actorId, String reason);

	boolean governed(UUID clubId);

	Optional<LocalDate> firstStartOf(UUID clubId, UUID accountId, LocalDate since, Set<UUID> ignoredScopeIds);

}
