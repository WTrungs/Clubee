package com.clubee.server.modules.member.repository;

import com.clubee.server.modules.member.entity.LeaveRequest;
import java.util.*;
import org.springframework.data.repository.Repository;

public interface LeaveRequestRepository extends Repository<LeaveRequest, UUID> {
    LeaveRequest saveAndFlush(LeaveRequest request);
    Optional<LeaveRequest> findByIdAndClubId(UUID id, UUID clubId);
    Optional<LeaveRequest> findByMembershipIdAndStatus(UUID membershipId, String status);
    Optional<LeaveRequest> findFirstByMembershipIdOrderByCreatedAtDescIdDesc(UUID membershipId);
    List<LeaveRequest> findByClubId(UUID clubId);
}
