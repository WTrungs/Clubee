package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.DuesExemptionKind;
import com.clubee.server.modules.finance.entity.DuesItem;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface DuesItemRepository extends Repository<DuesItem, UUID> {

	DuesItem saveAndFlush(DuesItem item);

	<S extends DuesItem> List<S> saveAll(Iterable<S> items);

	void flush();

	Optional<DuesItem> findByIdAndCampaignId(UUID id, UUID campaignId);

	List<DuesItem> findByCampaignId(UUID campaignId);

	List<DuesItem> findByAccountId(UUID accountId);

	List<DuesItem> findByAccountIdAndClubId(UUID accountId, UUID clubId);

	List<DuesItem> findByAccountIdAndCampaignIdIn(UUID accountId, Collection<UUID> campaignIds);

	@Query("select i from DuesItem i where i.campaignId in :campaignIds and i.paidAmount < i.amountDue")
	List<DuesItem> findOwingIn(@Param("campaignIds") Collection<UUID> campaignIds);

	@Query("select count(distinct i.accountId) from DuesItem i where i.campaignId in :campaignIds"
		+ " and i.paidAmount < i.amountDue")
	long countOwingMembersIn(@Param("campaignIds") Collection<UUID> campaignIds);

	default List<DuesItem> findOwing(Collection<UUID> campaignIds) {
		return campaignIds.isEmpty() ? List.of() : findOwingIn(campaignIds);
	}

	default long countOwingMembers(Collection<UUID> campaignIds) {
		return campaignIds.isEmpty() ? 0 : countOwingMembersIn(campaignIds);
	}

	@Query("""
		select new com.clubee.server.modules.finance.repository.DuesCampaignTotals(i.campaignId, count(i),
			sum(case when i.exemptionKind = :exempt or i.paidAmount >= i.amountDue then 1 else 0 end),
			sum(i.amountDue), sum(i.paidAmount))
		from DuesItem i
		where i.campaignId in :campaignIds
		group by i.campaignId
		""")
	List<DuesCampaignTotals> totalsOf(@Param("campaignIds") Collection<UUID> campaignIds,
		@Param("exempt") DuesExemptionKind exempt);

	default List<DuesCampaignTotals> totalsOf(Collection<UUID> campaignIds) {
		return campaignIds.isEmpty() ? List.of() : totalsOf(campaignIds, DuesExemptionKind.EXEMPT);
	}

}
