package com.clubee.server.modules.asset.repository;

import com.clubee.server.modules.asset.entity.AssetIncident;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AssetIncidentRepository extends Repository<AssetIncident, UUID> {

	AssetIncident save(AssetIncident incident);

	@Query("""
		SELECT i FROM AssetIncident i
		WHERE i.clubId = :clubId
			AND (:assetId IS NULL OR i.assetId = :assetId)
		ORDER BY i.reportedAt DESC, i.id DESC
		""")
	Page<AssetIncident> findByClub(
		@Param("clubId") UUID clubId,
		@Param("assetId") UUID assetId,
		Pageable pageable);

	@Query("""
		SELECT new com.clubee.server.modules.asset.repository.LoanIncidentCount(i.loanId, COUNT(i))
		FROM AssetIncident i
		WHERE i.loanId IN :loanIds
		GROUP BY i.loanId
		""")
	List<LoanIncidentCount> countByLoanIds(@Param("loanIds") Collection<UUID> loanIds);

}
