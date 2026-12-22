package com.clubee.server.modules.contribution.repository;

import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.contribution.entity.ContributionRecord;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface ContributionRecordRepository extends Repository<ContributionRecord, UUID> {

	ContributionRecord save(ContributionRecord record);

	@Query("""
		select r.accountId from ContributionRecord r
		where r.source = :source and r.refType = :refType and r.refId = :refId
			and r.refDay is not distinct from :refDay
		""")
	Set<UUID> findRecordedAccountIds(@Param("source") ContributionSource source,
		@Param("refType") ContributionRefType refType, @Param("refId") UUID refId, @Param("refDay") LocalDate refDay);

	@Query("""
		select new com.clubee.server.modules.contribution.repository.SourceTotalRow(
			r.accountId, r.source, sum(r.points), count(r))
		from ContributionRecord r
		where r.clubId = :clubId and r.recordedAt >= :from and r.recordedAt < :to
		group by r.accountId, r.source
		""")
	List<SourceTotalRow> totalsOf(@Param("clubId") UUID clubId, @Param("from") Instant from,
		@Param("to") Instant to);

	@Query("""
		select new com.clubee.server.modules.contribution.repository.SourceTotalRow(
			r.accountId, r.source, sum(r.points), count(r))
		from ContributionRecord r
		where r.clubId = :clubId and r.accountId = :accountId and r.recordedAt >= :from and r.recordedAt < :to
		group by r.accountId, r.source
		""")
	List<SourceTotalRow> totalsOf(@Param("clubId") UUID clubId, @Param("accountId") UUID accountId,
		@Param("from") Instant from, @Param("to") Instant to);

	List<ContributionRecord> findByClubIdAndAccountIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThanOrderByRecordedAtDescIdDesc(
		UUID clubId, UUID accountId, Instant from, Instant to);

	List<ContributionRecord> findByClubIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThanOrderByRecordedAtAscIdAsc(
		UUID clubId, Instant from, Instant to);

}
