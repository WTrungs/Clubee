package com.clubee.server.modules.event.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventAttendanceQuery {

	Optional<EventAttendanceInfo> findEvent(UUID clubId, UUID eventId);

	boolean isOrganizer(UUID clubId, UUID eventId, UUID accountId);

	boolean isEventLeadOrBoard(UUID clubId, UUID eventId, UUID accountId);

	boolean canExport(UUID clubId, UUID eventId, UUID accountId);

	List<UUID> seatedMemberIds(UUID eventId);

	List<EventGuestSummary> listGuestRegistrations(UUID eventId);

	Optional<EventGuestSummary> findGuestRegistration(UUID eventId, UUID registrationId);

}
