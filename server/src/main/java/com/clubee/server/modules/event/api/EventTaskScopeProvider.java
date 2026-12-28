package com.clubee.server.modules.event.api;

import com.clubee.server.modules.org.api.Permission;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface EventTaskScopeProvider {

	Optional<EventScopeInfo> findScope(UUID clubId, String scopeType, UUID scopeId);

	List<EventScopeInfo> listAssignableEventScopes(UUID clubId, UUID accountId);

	List<EventScopeInfo> listManagedEvents(UUID clubId, UUID accountId, Permission permission);

	EventGrants grantsInRunningEvents(UUID clubId, UUID accountId);

	boolean can(Permission permission, UUID clubId, String scopeType, UUID scopeId, UUID accountId);

	Map<UUID, String> staffRolesOf(UUID clubId, UUID eventId);

	boolean isEventParticipant(UUID eventId, UUID accountId);

	Set<UUID> staffedEventIds(UUID accountId);

}
