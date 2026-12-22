package com.clubee.server.modules.asset.repository;

import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AssetLoanRepository extends Repository<AssetLoan, UUID> {

	AssetLoan save(AssetLoan loan);

	Optional<AssetLoan> findByIdAndClubId(UUID id, UUID clubId);

	@Query("SELECT COALESCE(SUM(l.quantity), 0) FROM AssetLoan l WHERE l.assetId = :assetId AND l.status = 'ON_LOAN'")
	int sumOnLoanByAssetId(@Param("assetId") UUID assetId);

	@Query("""
		SELECT l.assetId, COALESCE(SUM(l.quantity), 0)
		FROM AssetLoan l
		WHERE l.assetId IN :assetIds AND l.status = 'ON_LOAN'
		GROUP BY l.assetId
		""")
	List<Object[]> sumOnLoanByAssetIds(@Param("assetIds") Collection<UUID> assetIds);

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

}
