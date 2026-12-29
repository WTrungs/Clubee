package com.clubee.server.modules.member.repository;

import com.clubee.server.modules.member.entity.MembershipInfoChange;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface MembershipInfoChangeRepository extends Repository<MembershipInfoChange, UUID> {

	MembershipInfoChange saveAndFlush(MembershipInfoChange change);

	List<MembershipInfoChange> findByMembershipIdOrderByOccurredAtDescCreatedAtDesc(UUID membershipId);

}
