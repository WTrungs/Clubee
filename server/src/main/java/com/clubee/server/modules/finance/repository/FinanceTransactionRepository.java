package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface FinanceTransactionRepository
	extends Repository<FinanceTransaction, UUID>, JpaSpecificationExecutor<FinanceTransaction> {

	FinanceTransaction saveAndFlush(FinanceTransaction transaction);

	Optional<FinanceTransaction> findByIdAndClubId(UUID id, UUID clubId);

	List<FinanceTransaction> findByIdIn(Collection<UUID> ids);

	List<FinanceTransaction> findByOriginalIdOrderBySortAtAsc(UUID originalId);

	List<FinanceTransaction> findBySupplementOfIdOrderBySortAtAsc(UUID supplementOfId);

	List<FinanceTransaction> findByFundIdAndStatusIn(UUID fundId, Collection<TransactionStatus> statuses);

	long countByFundIdAndStatusIn(UUID fundId, Collection<TransactionStatus> statuses);

	@Query("""
		select t from FinanceTransaction t
		where t.clubId = :clubId and t.status = :posted and t.type <> :transfer
			and t.occurredOn >= :from and t.occurredOn <= :to
		""")
	List<FinanceTransaction> findReportable(@Param("clubId") UUID clubId, @Param("posted") TransactionStatus posted,
		@Param("transfer") TransactionType transfer, @Param("from") LocalDate from, @Param("to") LocalDate to);

	default List<FinanceTransaction> findReportable(UUID clubId, LocalDate from, LocalDate to) {
		return findReportable(clubId, TransactionStatus.POSTED, TransactionType.TRANSFER, from, to);
	}

	@Query("select distinct t.proposerId from FinanceTransaction t where t.clubId = :clubId")
	List<UUID> findProposerIdsByClubId(@Param("clubId") UUID clubId);

	@Query("""
		select coalesce(sum(case when t.fundId = :fundId and t.direction = :out then -t.amount else t.amount end), 0)
		from FinanceTransaction t
		where t.status = :posted and (t.fundId = :fundId or t.targetFundId = :fundId)
		""")
	long sumBalance(@Param("fundId") UUID fundId, @Param("posted") TransactionStatus posted,
		@Param("out") Flow out);

	default long balanceOf(UUID fundId) {
		return sumBalance(fundId, TransactionStatus.POSTED, Flow.OUT);
	}

}
