package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.StaffSignupRequest;
import com.clubee.server.modules.event.entity.StaffSignupStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface StaffSignupRequestRepository extends Repository<StaffSignupRequest, UUID> {

	StaffSignupRequest save(StaffSignupRequest request);

	Optional<StaffSignupRequest> findByIdAndEventId(UUID id, UUID eventId);

	Optional<StaffSignupRequest> findBySubcommitteeIdAndAccountIdAndStatus(
		UUID subcommitteeId, UUID accountId, StaffSignupStatus status);

	List<StaffSignupRequest> findByEventIdAndAccountIdAndStatus(
		UUID eventId, UUID accountId, StaffSignupStatus status);

	List<StaffSignupRequest> findByEventIdAndStatusOrderByCreatedAtAscIdAsc(UUID eventId, StaffSignupStatus status);

}
