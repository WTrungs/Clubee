package com.clubee.server.modules.event.api;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface MemberEventDuties {

	Set<UUID> coHostSubcommitteesOf(UUID accountId);

	Set<UUID> activeCoHostSubcommitteesOf(UUID homeClubId, UUID accountId);

	Set<UUID> hostClubsOf(UUID homeClubId, UUID accountId);

	Map<UUID, EventDutyScope> describe(Collection<UUID> scopeIds);

	Set<UUID> leadsOfSiblingSubcommittees(UUID subcommitteeId);

	void replaceLead(UUID clubId, UUID scopeId, UUID accountId, UUID actorId, String reason);

	void withdraw(UUID clubId, UUID accountId, UUID actorId, String reason);

}
