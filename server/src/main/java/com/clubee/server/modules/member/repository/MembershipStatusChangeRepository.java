package com.clubee.server.modules.member.repository;

import com.clubee.server.modules.member.entity.MembershipStatusChange;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface MembershipStatusChangeRepository extends Repository<MembershipStatusChange, UUID> {

	MembershipStatusChange saveAndFlush(MembershipStatusChange change);

	List<MembershipStatusChange> findByMembershipIdOrderByOccurredAtDescCreatedAtDesc(UUID membershipId);

	List<MembershipStatusChange> findByClubIdOrderByOccurredAtDescCreatedAtDesc(UUID clubId);

}
