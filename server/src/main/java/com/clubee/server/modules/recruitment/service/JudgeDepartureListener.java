package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipStatusChanged;
import com.clubee.server.modules.org.api.RecruitmentPositionRecorder;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class JudgeDepartureListener {
    private final RecruitmentJudgeRepository judges;
    private final RecruitmentPositionRecorder positions;
    private final ClubMutationLock locks;
    private final Clock clock;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void membershipChanged(MembershipStatusChanged change) {
        if (change.toStatus() != MemberStatus.LEFT) return;
        locks.acquire(change.clubId());
        var reason = change.reason() == null || change.reason().isBlank() ? "Không còn là thành viên của CLB" : change.reason();
        positions.finishForPerson(change.clubId(), change.actorId(), change.accountId(), reason);
        for (var judge : judges.findByClubIdAndAccountIdAndEndedAtIsNull(change.clubId(), change.accountId())) {
            judge.finish(Instant.now(clock));
            judges.saveAndFlush(judge);
        }
    }
}
