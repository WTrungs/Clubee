package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

@org.springframework.stereotype.Repository("clubSessionRepository")
public interface SessionRepository extends Repository<Session, UUID> {

	Session save(Session session);

	List<Session> saveAll(Iterable<Session> sessions);

	Optional<Session> findByIdAndClubId(UUID id, UUID clubId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT s FROM Session s WHERE s.id = :id AND s.clubId = :clubId")
	Optional<Session> findByIdAndClubIdForUpdate(@Param("id") UUID id, @Param("clubId") UUID clubId);

	List<Session> findBySeriesIdOrderByStartAtAscIdAsc(UUID seriesId);

	List<Session> findBySeriesIdInOrderByStartAtAscIdAsc(Collection<UUID> seriesIds);

	@Query("""
		SELECT s FROM Session s
		WHERE s.clubId = :clubId
			AND (:scopeType IS NULL OR s.scopeType = :scopeType)
			AND (:departmentId IS NULL OR s.departmentId = :departmentId)
			AND (:keyword = '' OR s.searchText LIKE CONCAT('%', :keyword, '%'))
			AND s.endAt >= :now
		ORDER BY s.startAt ASC, s.id ASC
		""")
	Page<Session> searchUpcoming(
		@Param("clubId") UUID clubId,
		@Param("scopeType") SessionScopeType scopeType,
		@Param("departmentId") UUID departmentId,
		@Param("keyword") String keyword,
		@Param("now") Instant now,
		Pageable pageable);

	@Query("""
		SELECT s FROM Session s
		WHERE s.clubId = :clubId
			AND (:scopeType IS NULL OR s.scopeType = :scopeType)
			AND (:departmentId IS NULL OR s.departmentId = :departmentId)
			AND (:keyword = '' OR s.searchText LIKE CONCAT('%', :keyword, '%'))
			AND s.endAt < :now
		ORDER BY s.startAt DESC, s.id DESC
		""")
	Page<Session> searchPast(
		@Param("clubId") UUID clubId,
		@Param("scopeType") SessionScopeType scopeType,
		@Param("departmentId") UUID departmentId,
		@Param("keyword") String keyword,
		@Param("now") Instant now,
		Pageable pageable);

	@Query("""
		SELECT s FROM Session s
		WHERE s.clubId IN :clubIds
			AND s.startAt < :rangeEnd
			AND s.endAt > :rangeStart
		ORDER BY s.startAt ASC, s.title ASC
		""")
	List<Session> findOverlappingInClubs(
		@Param("clubIds") Collection<UUID> clubIds,
		@Param("rangeStart") Instant rangeStart,
		@Param("rangeEnd") Instant rangeEnd);

	@Query("""
		SELECT s FROM Session s
		WHERE s.cancelledAt IS NULL
			AND s.startAt < :to
			AND s.endAt > :from
		ORDER BY s.startAt ASC, s.id ASC
		""")
	List<Session> findHeldBetween(@Param("from") Instant from, @Param("to") Instant to);

	@Query("""
		SELECT s FROM Session s
		WHERE s.clubId = :clubId
			AND s.cancelledAt IS NULL
			AND s.endAt >= :now
			AND s.startAt < :startBefore
		ORDER BY s.startAt ASC, s.id ASC
		""")
	List<Session> findUnfinished(
		@Param("clubId") UUID clubId,
		@Param("now") Instant now,
		@Param("startBefore") Instant startBefore);

}
