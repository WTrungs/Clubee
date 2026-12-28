package com.clubee.server.modules.member.repository;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipCounts;
import com.clubee.server.modules.member.entity.Membership;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface MembershipRepository extends Repository<Membership, UUID> {

	List<Membership> findByAccountId(UUID accountId);

	Optional<Membership> findById(UUID id);

	Optional<Membership> findByIdAndClubId(UUID id, UUID clubId);

	List<Membership> findByAccountIdOrderByRequestedAtDesc(UUID accountId);

	List<Membership> findByClubIdAndAccountIdInOrderByRequestedAtDesc(UUID clubId, Collection<UUID> accountIds);

	@Query("select m.accountId from Membership m where m.clubId = :clubId and m.id = :id")
	Optional<UUID> findAccountId(@Param("clubId") UUID clubId, @Param("id") UUID id);

	@Query("""
		select distinct extract(year from m.joinedOn) from Membership m
		where m.clubId = :clubId and m.joinedOn is not null
		order by 1 desc
		""")
	List<Integer> findJoinYears(@Param("clubId") UUID clubId);

	Membership saveAndFlush(Membership membership);

	Optional<Membership> findByClubIdAndAccountIdAndStatusNot(UUID clubId, UUID accountId, MemberStatus status);

	List<Membership> findByAccountIdAndStatusNot(UUID accountId, MemberStatus status);

	List<Membership> findByAccountIdAndClubIdInAndStatusNot(UUID accountId, Collection<UUID> clubIds,
		MemberStatus status);

	List<Membership> findByClubIdAndStatusIn(UUID clubId, Collection<MemberStatus> statuses);

	@Query("""
		select new com.clubee.server.common.persistence.ClubCount(m.clubId, count(m)) from Membership m
		where m.clubId in :clubIds and m.status = 'PENDING'
		group by m.clubId
		""")
	List<ClubCount> countPendingByClub(@Param("clubIds") Collection<UUID> clubIds);

	long countByClubIdAndStatusIn(UUID clubId, Collection<MemberStatus> statuses);

	boolean existsByClubIdAndAccountIdAndJoinedOnIsNotNull(UUID clubId, UUID accountId);

	List<Membership> findByAccountIdAndJoinedOnIsNotNull(UUID accountId);

	@Query("""
		select new com.clubee.server.modules.member.api.MembershipCounts(
			count(case when m.status = 'PROBATION' then 1 end),
			count(case when m.status = 'ACTIVE' then 1 end),
			count(case when m.status = 'ON_LEAVE' then 1 end),
			count(case when m.joinedOn >= :from and m.joinedOn <= :to then 1 end),
			count(case when m.joinedOn is not null and m.leftOn >= :from and m.leftOn <= :to then 1 end))
		from Membership m
		where m.clubId = :clubId
		""")
	MembershipCounts countsOf(@Param("clubId") UUID clubId, @Param("from") LocalDate from, @Param("to") LocalDate to);

}
