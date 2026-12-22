package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.EventScheduleChange;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface EventScheduleChangeRepository extends Repository<EventScheduleChange, UUID> {

	EventScheduleChange save(EventScheduleChange change);

	Optional<EventScheduleChange> findTopByEventIdOrderByChangedAtDescIdDesc(UUID eventId);

}
