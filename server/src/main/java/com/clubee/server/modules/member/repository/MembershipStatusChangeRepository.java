package com.clubee.server.modules.member.repository;

import com.clubee.server.modules.member.entity.MembershipStatusChange;
import java.util.*;
import org.springframework.data.repository.Repository;

public interface MembershipStatusChangeRepository extends Repository<MembershipStatusChange, UUID> {
    MembershipStatusChange saveAndFlush(MembershipStatusChange change);
    List<MembershipStatusChange> findByMembershipIdOrderByChangedAtDescIdDesc(UUID membershipId);
}
