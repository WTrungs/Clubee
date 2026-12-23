package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.entity.FundStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface FundRepository extends Repository<Fund, UUID> {

	Fund saveAndFlush(Fund fund);

	Optional<Fund> findByClubIdAndKind(UUID clubId, FundKind kind);

	Optional<Fund> findByIdAndClubId(UUID id, UUID clubId);

	List<Fund> findByClubId(UUID clubId);

	List<Fund> findByIdIn(Collection<UUID> ids);

	List<Fund> findByClubIdAndStatus(UUID clubId, FundStatus status);

	Optional<Fund> findByEventId(UUID eventId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select f from Fund f where f.id = :id")
	Optional<Fund> lockById(@Param("id") UUID id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select f from Fund f where f.id = :id and f.clubId = :clubId")
	Optional<Fund> lockByIdAndClubId(@Param("id") UUID id, @Param("clubId") UUID clubId);

}
