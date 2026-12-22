package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.CoHostStatus;
import com.clubee.server.modules.event.entity.EventCoHost;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface EventCoHostRepository extends Repository<EventCoHost, UUID> {
	EventCoHost saveAndFlush(EventCoHost invitation);
	Optional<EventCoHost> findById(UUID id);
	Optional<EventCoHost> findByIdAndGuestClubId(UUID id, UUID clubId);
	Optional<EventCoHost> findByIdAndEventId(UUID id, UUID eventId);
	List<EventCoHost> findByEventIdOrderByInvitedAtDescIdDesc(UUID eventId);
	List<EventCoHost> findByGuestClubIdOrderByInvitedAtDescIdDesc(UUID clubId);
	List<EventCoHost> findByEventIdInAndStatus(Collection<UUID> eventIds, CoHostStatus status);
	boolean existsByEventIdAndGuestClubIdAndStatusIn(UUID eventId, UUID clubId, Collection<CoHostStatus> statuses);
}
