package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionAttendanceRecord;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AttendanceStatisticsRepository extends Repository<SessionAttendanceRecord, UUID> {

	@Query("""
		select s from Session s
		where s.clubId = :clubId and s.cancelledAt is null
			and s.startAt >= :start and s.startAt < :end and s.startAt <= :now
		order by s.startAt desc, s.id desc
		""")
	List<Session> findStartedSessions(@Param("clubId") UUID clubId, @Param("start") Instant start,
		@Param("end") Instant end, @Param("now") Instant now);

	@Query("""
		select new com.clubee.server.modules.attendance.repository.ActivityStatusCount(r.sessionId, r.status, count(r))
		from SessionAttendanceRecord r
		where r.sessionId in :sessionIds
		group by r.sessionId, r.status
		""")
	List<ActivityStatusCount> countBySession(@Param("sessionIds") Collection<UUID> sessionIds);

}
