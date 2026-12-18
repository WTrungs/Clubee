package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequestStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AbsenceRequestRepository extends Repository<AbsenceRequest, UUID> {

	AbsenceRequest save(AbsenceRequest request);

	Optional<AbsenceRequest> findByIdAndSessionIdAndClubId(UUID id, UUID sessionId, UUID clubId);

	@Query("""
		SELECT a FROM AbsenceRequest a
		WHERE a.sessionId = :sessionId AND a.accountId = :accountId AND a.status IN ('PENDING', 'APPROVED')
		""")
	Optional<AbsenceRequest> findActive(@Param("sessionId") UUID sessionId, @Param("accountId") UUID accountId);

	@Query("""
		SELECT a FROM AbsenceRequest a
		WHERE a.sessionId = :sessionId AND a.accountId = :accountId AND a.status <> 'WITHDRAWN'
		ORDER BY a.createdAt DESC, a.id DESC
		""")
	List<AbsenceRequest> findNonWithdrawnByAccount(@Param("sessionId") UUID sessionId, @Param("accountId") UUID accountId);

	List<AbsenceRequest> findBySessionIdOrderByCreatedAtDescIdDesc(UUID sessionId);

	long countBySessionIdAndStatus(UUID sessionId, AbsenceRequestStatus status);

}
