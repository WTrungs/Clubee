package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AdvanceRepository extends Repository<Advance, UUID> {

	Advance saveAndFlush(Advance advance);

	Optional<Advance> findByIdAndClubId(UUID id, UUID clubId);

	List<Advance> findByClubId(UUID clubId);

	List<Advance> findByFundId(UUID fundId);

	List<Advance> findByClubIdAndRequesterIdAndStatusIn(UUID clubId, UUID requesterId,
		Collection<AdvanceStatus> statuses);

	boolean existsByFundIdAndRequesterId(UUID fundId, UUID requesterId);

	long countByFundIdAndStatusIn(UUID fundId, Collection<AdvanceStatus> statuses);

	long countByClubIdAndStatusInAndSettleByBefore(UUID clubId, Collection<AdvanceStatus> statuses,
		LocalDate date);

	boolean existsByClubIdAndRequesterIdAndStatusIn(UUID clubId, UUID requesterId,
		Collection<AdvanceStatus> statuses);

}
