package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.club.api.ClubMembershipPolicyQuery;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentClubs {
    private final ClubMembershipPolicyQuery clubs;

    ClubMembershipPolicy of(UUID clubId) {
        return clubs.find(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
    }

    Map<UUID, ClubMembershipPolicy> of(Collection<UUID> clubIds) {
        return clubIds.stream().distinct().map(this::of).collect(Collectors.toMap(ClubMembershipPolicy::clubId, Function.identity()));
    }
}
