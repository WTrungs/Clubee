package com.clubee.server.modules.event.repository;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface EventCoHostRepository extends Repository<EventCoHost, UUID> {

	EventCoHost save(EventCoHost coHost);

	EventCoHost saveAndFlush(EventCoHost coHost);

	Optional<EventCoHost> findByIdAndEventIdAndHostClubId(UUID id, UUID eventId, UUID hostClubId);

	@Query("SELECT c.coHostClubId FROM EventCoHost c WHERE c.id = :id")
	Optional<UUID> findCoHostClubId(@Param("id") UUID id);

	Optional<EventCoHost> findByIdAndCoHostClubId(UUID id, UUID coHostClubId);

	List<EventCoHost> findByEventIdOrderByInvitedAtDescIdDesc(UUID eventId);

	List<EventCoHost> findByEventIdAndStatus(UUID eventId, EventCoHostStatus status);

	List<EventCoHost> findByHostClubIdAndStatus(UUID hostClubId, EventCoHostStatus status);

	List<EventCoHost> findByCoHostClubIdOrderByInvitedAtDescIdDesc(UUID coHostClubId);

	@Query("""
		SELECT new com.clubee.server.common.persistence.ClubCount(c.coHostClubId, COUNT(c))
		FROM EventCoHost c JOIN Event e ON e.id = c.eventId
		WHERE c.coHostClubId IN :clubIds AND c.status = 'SENT' AND e.status IN :eventStatuses
		GROUP BY c.coHostClubId
		""")
	List<ClubCount> countUnansweredByClub(@Param("clubIds") Collection<UUID> clubIds,
		@Param("eventStatuses") Collection<EventStatus> eventStatuses);

	boolean existsByEventIdAndCoHostClubIdAndStatusIn(
		UUID eventId, UUID coHostClubId, Collection<EventCoHostStatus> statuses);

}
