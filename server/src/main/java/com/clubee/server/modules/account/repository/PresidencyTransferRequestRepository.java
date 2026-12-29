package com.clubee.server.modules.account.repository;

import com.clubee.server.modules.account.entity.PresidencyTransferRequest;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

public interface PresidencyTransferRequestRepository extends Repository<PresidencyTransferRequest, UUID> {
	PresidencyTransferRequest saveAndFlush(PresidencyTransferRequest request);
	Optional<PresidencyTransferRequest> findById(UUID id);
	@Query("select request.clubId from PresidencyTransferRequest request where request.id = :id")
	Optional<UUID> findClubId(@Param("id") UUID id);
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<PresidencyTransferRequest> findForUpdateById(UUID id);
	List<PresidencyTransferRequest> findByStatusOrderByCreatedAtAsc(String status);
}
