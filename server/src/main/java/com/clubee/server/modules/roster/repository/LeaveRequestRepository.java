package com.clubee.server.modules.roster.repository;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.roster.entity.LeaveRequest;
import com.clubee.server.modules.roster.entity.LeaveRequestStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface LeaveRequestRepository extends Repository<LeaveRequest, UUID> {

	LeaveRequest saveAndFlush(LeaveRequest request);

	Optional<LeaveRequest> findByIdAndClubId(UUID id, UUID clubId);

	Optional<LeaveRequest> findByMembershipIdAndStatus(UUID membershipId, LeaveRequestStatus status);

	Optional<LeaveRequest> findFirstByMembershipIdOrderByCreatedAtDescIdDesc(UUID membershipId);

	List<LeaveRequest> findByClubIdAndStatusOrderByCreatedAtAscIdAsc(UUID clubId, LeaveRequestStatus status);

	List<LeaveRequest> findByClubIdAndStatusNotOrderByDecidedAtDescIdAsc(UUID clubId, LeaveRequestStatus status);

	@Query("""
		select new com.clubee.server.common.persistence.ClubCount(r.clubId, count(r)) from LeaveRequest r
		where r.clubId in :clubIds and r.status = 'PENDING' and r.accountId <> :accountId
		group by r.clubId
		""")
	List<ClubCount> countPendingFromOthers(@Param("clubIds") Collection<UUID> clubIds,
		@Param("accountId") UUID accountId);

}
