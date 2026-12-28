package com.clubee.server.modules.asset.repository;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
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

public interface AssetLoanRepository extends Repository<AssetLoan, UUID> {

	AssetLoan saveAndFlush(AssetLoan loan);

	Optional<AssetLoan> findByIdAndClubId(UUID id, UUID clubId);

	List<AssetLoan> findByClubIdInAndIdIn(Collection<UUID> clubIds, Collection<UUID> ids);

	@Query("""
		SELECT l FROM AssetLoan l
		WHERE l.assetId IN :assetIds AND l.status IN ('PENDING', 'ON_LOAN')
		ORDER BY l.requestedAt, l.id
		""")
	List<AssetLoan> findActiveByAssetIds(@Param("assetIds") Collection<UUID> assetIds);

	@Query("""
		SELECT l FROM AssetLoan l
		WHERE l.clubId = :clubId
			AND (:borrowerId IS NULL OR l.borrowerId = :borrowerId)
			AND (:status IS NULL OR l.status = :status)
			AND (:assetId IS NULL OR l.assetId = :assetId)
		""")
	List<AssetLoan> findFiltered(
		@Param("clubId") UUID clubId,
		@Param("borrowerId") UUID borrowerId,
		@Param("status") AssetLoanStatus status,
		@Param("assetId") UUID assetId);

	@Query("""
		SELECT new com.clubee.server.common.persistence.ClubCount(l.clubId, COUNT(l)) FROM AssetLoan l
		WHERE l.clubId IN :clubIds AND l.status = 'PENDING'
		GROUP BY l.clubId
		""")
	List<ClubCount> countPendingByClub(@Param("clubIds") Collection<UUID> clubIds);

	@Query("""
		SELECT l FROM AssetLoan l
		WHERE l.status = 'ON_LOAN' AND l.dueOn < :today AND l.overdueNotifiedAt IS NULL
		ORDER BY l.dueOn, l.id
		""")
	List<AssetLoan> findOverdueNotNotified(@Param("today") LocalDate today);

	@Modifying
	@Query("""
		UPDATE AssetLoan l SET l.overdueNotifiedAt = :now
		WHERE l.id = :id AND l.status = 'ON_LOAN' AND l.dueOn < :today AND l.overdueNotifiedAt IS NULL
		""")
	int markOverdueNotified(@Param("id") UUID id, @Param("today") LocalDate today, @Param("now") Instant now);

}
