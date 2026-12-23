package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface EventActivityRepository extends Repository<Event, UUID> {

	@Query("""
		select e from Event e
		where e.clubId in :clubIds
			and e.openToGuests = true
			and e.status = 'REGISTRATION_OPEN'
			and e.startAt > :now
			and (e.registrationDeadline is null or e.registrationDeadline > :now)
		""")
	List<Event> findAcceptingGuests(@Param("clubIds") Collection<UUID> clubIds, @Param("now") Instant now);

	@Query("""
		select e from Event e
		where e.clubId = :clubId
			and e.publicActivity = true
			and e.endAt > :now
			and (e.status = 'ONGOING' or (e.status in ('APPROVED', 'REGISTRATION_OPEN') and e.startAt <= :now))
		order by e.startAt, e.id
		""")
	List<Event> findOngoingPublic(@Param("clubId") UUID clubId, @Param("now") Instant now);

	@Query("""
		select e from Event e
		where e.clubId = :clubId
			and e.publicActivity = true
			and (e.status in ('ENDED', 'CLOSED')
				or (e.status in ('APPROVED', 'REGISTRATION_OPEN', 'ONGOING') and e.endAt <= :now))
		order by e.startAt desc, e.id desc
		""")
	Page<Event> findPastPublic(@Param("clubId") UUID clubId, @Param("now") Instant now, Pageable pageable);

	@Query("""
		select e from Event e
		where e.clubId = :clubId and e.endAt > :now
		order by e.startAt, e.id
		""")
	List<Event> findUnfinished(@Param("clubId") UUID clubId, @Param("now") Instant now);

	@Query("""
		select e.name from Event e
		where e.clubId = :clubId
			and (e.status not in ('CLOSED', 'CANCELLED')
				or (e.status = 'CANCELLED' and e.id in :unsettledEventIds))
		order by e.startAt, e.id
		""")
	List<String> findUnclosedNames(@Param("clubId") UUID clubId,
		@Param("unsettledEventIds") Collection<UUID> unsettledEventIds);

	@Query("""
		select new com.clubee.server.modules.event.repository.EventSeatCount(r.eventId, count(r))
		from EventRegistration r
		where r.eventId in :eventIds and r.status in :statuses
		group by r.eventId
		""")
	List<EventSeatCount> countSeats(@Param("eventIds") Collection<UUID> eventIds,
		@Param("statuses") Collection<EventRegistrationStatus> statuses);

}
