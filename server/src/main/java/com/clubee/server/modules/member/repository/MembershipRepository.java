package com.clubee.server.modules.member.repository;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.entity.Membership;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface MembershipRepository extends Repository<Membership, UUID> {

	Membership saveAndFlush(Membership membership);

	Optional<Membership> findByClubIdAndAccountIdAndStatusNot(UUID clubId, UUID accountId, MemberStatus status);

	List<Membership> findByAccountIdAndStatusNot(UUID accountId, MemberStatus status);

	List<Membership> findByAccountIdAndClubIdInAndStatusNot(UUID accountId, Collection<UUID> clubIds,
		MemberStatus status);

	List<Membership> findByClubIdAndStatusIn(UUID clubId, Collection<MemberStatus> statuses);

	long countByClubIdAndStatusIn(UUID clubId, Collection<MemberStatus> statuses);

	boolean existsByClubIdAndAccountIdAndJoinedOnIsNotNull(UUID clubId, UUID accountId);

	List<Membership> findByAccountIdAndJoinedOnIsNotNull(UUID accountId);

}
