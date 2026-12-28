package com.clubee.server.modules.org.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

public interface StandingPositions {

	List<StandingPosition> findOpen(UUID clubId);

	OptionalInt authorityOf(UUID clubId, UUID accountId, Permission permission);

	OptionalInt levelOf(UUID clubId, UUID accountId);

	boolean assignable(UUID clubId);

	Optional<LocalDate> firstStartOf(UUID clubId, UUID accountId, LocalDate since, Set<UUID> ignoredScopeIds);

}
