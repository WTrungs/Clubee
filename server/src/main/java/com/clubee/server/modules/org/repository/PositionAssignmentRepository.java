package com.clubee.server.modules.org.repository;

import com.clubee.server.modules.org.entity.PositionAssignment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface PositionAssignmentRepository extends Repository<PositionAssignment, UUID> {

	List<PositionAssignment> findByClubId(UUID clubId);

	Optional<PositionAssignment> findByIdAndClubId(UUID id, UUID clubId);

	PositionAssignment saveAndFlush(PositionAssignment position);

	List<PositionAssignment> findByClubIdAndAccountIdAndRevokedAtIsNull(UUID clubId, UUID accountId);

	List<PositionAssignment> findByClubIdAndAccountId(UUID clubId, UUID accountId);

	List<PositionAssignment> findByClubIdAndRevokedAtIsNull(UUID clubId);

}
