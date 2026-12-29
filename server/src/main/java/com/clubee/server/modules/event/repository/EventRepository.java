package com.clubee.server.modules.event.repository;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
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

	List<Event> findByIdIn(Collection<UUID> ids);

	@Query("SELECT e FROM Event e WHERE e.startAt < :to AND e.endAt > :from ORDER BY e.startAt ASC, e.id ASC")
	List<Event> findOverlapping(@Param("from") Instant from, @Param("to") Instant to);

	List<Event> findByClubIdAndStatusIn(UUID clubId, Collection<EventStatus> statuses);

	@Query("""
		SELECT new com.clubee.server.common.persistence.ClubCount(e.clubId, COUNT(e)) FROM Event e
		WHERE e.clubId IN :clubIds AND e.status = :status
		GROUP BY e.clubId
		""")
	List<ClubCount> countByClubAndStatus(@Param("clubIds") Collection<UUID> clubIds,
		@Param("status") EventStatus status);

	@Query("""
		SELECT e FROM Event e
		WHERE e.clubId IN :clubIds
		  AND e.startAt < :to
		  AND e.endAt > :from
		ORDER BY e.startAt ASC, e.id ASC
		""")
	List<Event> findOverlappingByClubIds(
		@Param("clubIds") Collection<UUID> clubIds,
		@Param("from") Instant from,
		@Param("to") Instant to);

}
