package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.Event;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface EventStatisticsRepository extends Repository<Event, UUID> {

	@Query("""
		select e from Event e
		where e.clubId = :clubId and e.startAt >= :start and e.startAt < :end
		""")
	List<Event> findStartingIn(@Param("clubId") UUID clubId, @Param("start") Instant start,
		@Param("end") Instant end);

	@Query("""
		select new com.clubee.server.modules.event.repository.EventNameRow(e.id, e.name) from Event e
		where e.id in :eventIds
		""")
	List<EventNameRow> findNames(@Param("eventIds") Collection<UUID> eventIds);

	@Query("""
		select new com.clubee.server.modules.event.repository.RegistrationStatusCount(r.status, count(r),
			count(case when r.accountId is null then 1 end))
		from EventRegistration r
		where r.eventId = :eventId
		group by r.status
		""")
	List<RegistrationStatusCount> countRegistrations(@Param("eventId") UUID eventId);

}
