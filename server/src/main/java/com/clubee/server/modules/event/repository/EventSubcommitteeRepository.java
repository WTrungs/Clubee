package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.EventSubcommittee;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface EventSubcommitteeRepository extends Repository<EventSubcommittee, UUID> {

	EventSubcommittee save(EventSubcommittee subcommittee);

	EventSubcommittee saveAndFlush(EventSubcommittee subcommittee);

	List<EventSubcommittee> findByIdIn(Collection<UUID> ids);

	Optional<EventSubcommittee> findByIdAndEventId(UUID id, UUID eventId);

	Optional<EventSubcommittee> findByIdAndClubId(UUID id, UUID clubId);

	List<EventSubcommittee> findByEventIdOrderByCreatedAtAscIdAsc(UUID eventId);

	List<EventSubcommittee> findByEventIdInOrderByCreatedAtAscIdAsc(Collection<UUID> eventIds);

}
