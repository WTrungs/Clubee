package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface SessionRegistrationRepository extends Repository<SessionRegistration, UUID> {

	SessionRegistration save(SessionRegistration registration);

	Optional<SessionRegistration> findByIdAndSessionIdAndClubId(UUID id, UUID sessionId, UUID clubId);

	@Query("""
		SELECT r FROM SessionRegistration r
		WHERE r.sessionId = :sessionId AND r.accountId = :accountId AND r.status <> 'CANCELLED'
		""")
	Optional<SessionRegistration> findActive(@Param("sessionId") UUID sessionId, @Param("accountId") UUID accountId);

	@Query("""
		SELECT r FROM SessionRegistration r
		WHERE r.sessionId IN :sessionIds AND r.accountId = :accountId AND r.status <> 'CANCELLED'
		""")
	List<SessionRegistration> findActiveBySessionIdsAndAccount(
		@Param("sessionIds") Collection<UUID> sessionIds,
		@Param("accountId") UUID accountId);

	@Query("SELECT r FROM SessionRegistration r WHERE r.sessionId IN :sessionIds AND r.status <> 'CANCELLED'")
	List<SessionRegistration> findActiveBySessionIds(@Param("sessionIds") Collection<UUID> sessionIds);

	List<SessionRegistration> findBySessionIdAndStatusOrderByRegisteredAtAscIdAsc(
		UUID sessionId, RegistrationStatus status);

	@Query("""
		SELECT r FROM SessionRegistration r
		WHERE r.sessionId = :sessionId AND r.status <> 'CANCELLED'
		ORDER BY CASE WHEN r.status = 'CONFIRMED' THEN 0 ELSE 1 END, r.registeredAt ASC, r.id ASC
		""")
	List<SessionRegistration> findAllActiveBySessionId(@Param("sessionId") UUID sessionId);

	long countBySessionIdAndStatus(UUID sessionId, RegistrationStatus status);

}
