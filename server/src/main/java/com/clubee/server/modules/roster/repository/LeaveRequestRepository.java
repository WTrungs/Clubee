package com.clubee.server.modules.roster.repository;

import com.clubee.server.modules.roster.entity.LeaveRequest;
import com.clubee.server.modules.roster.entity.LeaveRequestStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface LeaveRequestRepository extends Repository<LeaveRequest, UUID> {

	LeaveRequest saveAndFlush(LeaveRequest request);

	Optional<LeaveRequest> findByIdAndClubId(UUID id, UUID clubId);

	Optional<LeaveRequest> findByMembershipIdAndStatus(UUID membershipId, LeaveRequestStatus status);

	Optional<LeaveRequest> findFirstByMembershipIdOrderByCreatedAtDescIdDesc(UUID membershipId);

	List<LeaveRequest> findByClubIdAndStatusOrderByCreatedAtAscIdAsc(UUID clubId, LeaveRequestStatus status);

	List<LeaveRequest> findByClubIdAndStatusNotOrderByDecidedAtDescIdAsc(UUID clubId, LeaveRequestStatus status);

}
