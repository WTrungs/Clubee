package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.TransactionStatus;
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
