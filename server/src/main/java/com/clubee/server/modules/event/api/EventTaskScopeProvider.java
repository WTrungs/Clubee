package com.clubee.server.modules.event.api;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface EventTaskScopeProvider {

	Optional<EventScopeInfo> findScope(UUID clubId, String scopeType, UUID scopeId);

	List<EventScopeInfo> listAssignableEventScopes(UUID clubId, UUID accountId, boolean clubWideAssign);

	List<EventScopeInfo> listManagedEvents(UUID clubId, UUID accountId, boolean isBoard);

	boolean canManageEventScope(UUID clubId, String scopeType, UUID scopeId, UUID accountId, boolean clubWide);

	boolean isEventParticipant(UUID eventId, UUID accountId);

	Set<UUID> staffedEventIds(UUID accountId);

}
