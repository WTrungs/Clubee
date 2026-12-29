package com.clubee.server.modules.asset.repository;

import com.clubee.server.modules.asset.entity.Asset;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AssetStatisticsRepository extends Repository<Asset, UUID> {

	@Query("""
		select new com.clubee.server.modules.asset.repository.AssetQuantityTotals(count(a),
			coalesce(sum(a.goodQty), 0L), coalesce(sum(a.damagedQty), 0L), coalesce(sum(a.lostQty), 0L),
			coalesce(sum(a.disposedQty), 0L), coalesce(sum(a.unitValue * (a.goodQty + a.damagedQty)), 0L))
		from Asset a
		where a.clubId = :clubId
		""")
	AssetQuantityTotals quantitiesOf(@Param("clubId") UUID clubId);

	@Query("""
		select new com.clubee.server.modules.asset.repository.AssetLoanTotals(
			coalesce(sum(case when l.status = 'ON_LOAN' then l.quantity else 0 end), 0L),
			count(case when l.status = 'ON_LOAN' and l.dueOn < :today then 1 end),
			count(case when l.status <> 'REJECTED' and l.decidedAt >= :start and l.decidedAt < :end then 1 end))
		from AssetLoan l
		where l.clubId = :clubId
		""")
	AssetLoanTotals loansOf(@Param("clubId") UUID clubId, @Param("today") LocalDate today,
		@Param("start") Instant start, @Param("end") Instant end);

	@Query("""
		select count(i) from AssetIncident i
		where i.clubId = :clubId and i.reportedAt >= :start and i.reportedAt < :end
		""")
	long countIncidents(@Param("clubId") UUID clubId, @Param("start") Instant start, @Param("end") Instant end);

}
