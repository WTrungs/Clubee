package com.clubee.server.modules.attendance.repository;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequestStatus;
import java.util.Collection;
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

	@Query("""
		SELECT new com.clubee.server.modules.attendance.repository.PendingAbsences(a.sessionId, COUNT(a))
		FROM AbsenceRequest a
		WHERE a.sessionId IN :sessionIds AND a.status = 'PENDING'
		GROUP BY a.sessionId
		""")
	List<PendingAbsences> countPendingBySession(@Param("sessionIds") Collection<UUID> sessionIds);

	@Query("""
		SELECT new com.clubee.server.common.persistence.ClubCount(a.clubId, COUNT(a))
		FROM AbsenceRequest a JOIN Session s ON s.id = a.sessionId
		WHERE a.status = 'PENDING' AND s.cancelledAt IS NULL AND s.attendanceClosedAt IS NULL
			AND (a.clubId IN :managedClubIds OR s.departmentId IN :managedDepartmentIds
				OR (a.clubId IN :workingClubIds AND s.createdBy = :accountId))
		GROUP BY a.clubId
		""")
	List<ClubCount> countReviewableByClub(@Param("managedClubIds") Collection<UUID> managedClubIds,
		@Param("managedDepartmentIds") Collection<UUID> managedDepartmentIds,
		@Param("workingClubIds") Collection<UUID> workingClubIds, @Param("accountId") UUID accountId);

}
