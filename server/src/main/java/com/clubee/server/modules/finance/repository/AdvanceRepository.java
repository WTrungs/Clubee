package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AdvanceRepository extends Repository<Advance, UUID> {

	Advance saveAndFlush(Advance advance);

	Optional<Advance> findByIdAndClubId(UUID id, UUID clubId);

	List<Advance> findByClubId(UUID clubId);

	List<Advance> findByFundId(UUID fundId);

	List<Advance> findByClubIdInAndStatusIn(Collection<UUID> clubIds, Collection<AdvanceStatus> statuses);

	List<Advance> findByClubIdAndRequesterIdAndStatusIn(UUID clubId, UUID requesterId,
		Collection<AdvanceStatus> statuses);

	boolean existsByFundIdAndRequesterId(UUID fundId, UUID requesterId);

	long countByFundIdAndStatusIn(UUID fundId, Collection<AdvanceStatus> statuses);

	long countByClubIdAndStatusInAndSettleByBefore(UUID clubId, Collection<AdvanceStatus> statuses,
		LocalDate date);

	boolean existsByClubIdAndRequesterIdAndStatusIn(UUID clubId, UUID requesterId,
		Collection<AdvanceStatus> statuses);

	@Query("""
		select a from Advance a
		where a.status in :held and a.settleBy between :today and :lastDay and a.remindedAt is null
		order by a.settleBy, a.id
		""")
	List<Advance> findNotReminded(@Param("held") Collection<AdvanceStatus> held, @Param("today") LocalDate today,
		@Param("lastDay") LocalDate lastDay);

	@Query("""
		select a from Advance a
		where a.status in :held and a.settleBy < :today and a.overdueNotifiedAt is null
		order by a.settleBy, a.id
		""")
	List<Advance> findOverdueNotNotified(@Param("held") Collection<AdvanceStatus> held,
		@Param("today") LocalDate today);

	@Modifying
	@Query("""
		update Advance a set a.remindedAt = :now
		where a.id = :id and a.status in :held and a.settleBy between :today and :lastDay and a.remindedAt is null
		""")
	int markReminded(@Param("id") UUID id, @Param("held") Collection<AdvanceStatus> held,
		@Param("today") LocalDate today, @Param("lastDay") LocalDate lastDay, @Param("now") Instant now);

	@Modifying
	@Query("""
		update Advance a set a.overdueNotifiedAt = :now
		where a.id = :id and a.status in :held and a.settleBy < :today and a.overdueNotifiedAt is null
		""")
	int markOverdueNotified(@Param("id") UUID id, @Param("held") Collection<AdvanceStatus> held,
		@Param("today") LocalDate today, @Param("now") Instant now);

}
