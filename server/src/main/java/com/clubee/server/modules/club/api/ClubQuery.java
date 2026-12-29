package com.clubee.server.modules.club.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ClubQuery {

	Optional<ClubSnapshot> find(UUID clubId);

	ClubFinanceSettings financeSettingsOf(UUID clubId);

	Set<UUID> dissolvedAmong(Collection<UUID> clubIds);

	Map<UUID, String> namesOf(Collection<UUID> clubIds);

	boolean contributionLeaderboardEnabled(UUID clubId);

}
