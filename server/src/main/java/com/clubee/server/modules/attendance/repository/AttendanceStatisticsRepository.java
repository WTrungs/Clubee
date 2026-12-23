package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionAttendanceRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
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

	@Query("""
		select new com.clubee.server.modules.attendance.repository.SessionHistoryRow(r.id, s.id, s.title, s.startAt,
			r.status, r.method,
			case when exists (select 1 from SessionAttendanceChange c where c.recordId = r.id) then true else false end)
		from SessionAttendanceRecord r join Session s on s.id = r.sessionId
		where r.accountId = :accountId and r.clubId = :clubId and s.startAt >= :start and s.startAt < :end
		""")
	List<SessionHistoryRow> findSessionHistory(@Param("clubId") UUID clubId, @Param("accountId") UUID accountId,
		@Param("start") Instant start, @Param("end") Instant end);

	@Query("""
		select new com.clubee.server.modules.attendance.repository.EventHistoryRow(r.id, r.eventId, r.dayDate,
			r.status, r.method,
			case when exists (select 1 from EventAttendanceChange c where c.recordId = r.id) then true else false end)
		from EventAttendanceRecord r
		where r.accountId = :accountId and r.clubId = :clubId and r.dayDate >= :from and r.dayDate <= :to
		""")
	List<EventHistoryRow> findEventHistory(@Param("clubId") UUID clubId, @Param("accountId") UUID accountId,
		@Param("from") LocalDate from, @Param("to") LocalDate to);

	@Query("""
		select new com.clubee.server.modules.attendance.repository.StatusCount(r.accountId, r.status, count(r))
		from SessionAttendanceRecord r join Session s on s.id = r.sessionId
		where r.accountId in :accountIds and r.clubId = :clubId and s.startAt >= :start and s.startAt < :end
		group by r.accountId, r.status
		""")
	List<StatusCount> countSessionStatuses(@Param("clubId") UUID clubId,
		@Param("accountIds") Collection<UUID> accountIds, @Param("start") Instant start, @Param("end") Instant end);

	@Query("""
		select new com.clubee.server.modules.attendance.repository.StatusCount(r.accountId, r.status, count(r))
		from EventAttendanceRecord r
		where r.accountId in :accountIds and r.clubId = :clubId and r.dayDate >= :from and r.dayDate <= :to
		group by r.accountId, r.status
		""")
	List<StatusCount> countEventStatuses(@Param("clubId") UUID clubId,
		@Param("accountIds") Collection<UUID> accountIds, @Param("from") LocalDate from, @Param("to") LocalDate to);

	@Query("""
		select new com.clubee.server.modules.attendance.repository.EventDayRecord(r.accountId, r.dayDate, r.status,
			r.extra)
		from EventAttendanceRecord r
		where r.eventId = :eventId
		""")
	List<EventDayRecord> findEventRecords(@Param("eventId") UUID eventId);

	@Query("select d.dayDate from EventAttendanceDay d where d.eventId = :eventId and d.closedAt is not null")
	Set<LocalDate> findClosedDays(@Param("eventId") UUID eventId);

	@Query("select distinct c.registrationId from EventGuestCheckIn c where c.eventId = :eventId")
	Set<UUID> findCheckedInRegistrations(@Param("eventId") UUID eventId);

}
