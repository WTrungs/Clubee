package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.Event;
import java.time.Instant;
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

}
