package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.Event;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends Repository<Event, UUID> {

	Event save(Event event);

	Event saveAndFlush(Event event);

	Optional<Event> findById(UUID id);

	Optional<Event> findByIdAndClubId(UUID id, UUID clubId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT e FROM Event e WHERE e.id = :id AND e.clubId = :clubId")
	Optional<Event> findByIdAndClubIdForUpdate(@Param("id") UUID id, @Param("clubId") UUID clubId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT e FROM Event e WHERE e.id = :id")
	Optional<Event> findByIdForUpdate(@Param("id") UUID id);

	List<Event> findByClubIdOrderByStartAtDescIdDesc(UUID clubId);

}
