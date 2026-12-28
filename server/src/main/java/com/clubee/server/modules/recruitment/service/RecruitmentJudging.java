package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.repository.ScorecardRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentJudging {
    private final RecruitmentJudgeRepository judges;
    private final ScorecardRepository scorecards;
    private final RecruitmentGate gate;

    boolean isJudge(Recruitment recruitment, UUID accountId) {
        return recruitment.getClosedAt() == null
            && judges.existsByClubIdAndRecruitmentIdAndAccountIdAndEndedAtIsNull(recruitment.getClubId(), recruitment.getId(), accountId)
            && gate.canView(recruitment.getClubId(), accountId, recruitment.getId());
    }

    boolean criteriaLocked(Recruitment recruitment) {
        return scorecards.existsByRecruitmentIdAndSubmittedAtIsNotNull(recruitment.getId());
    }
}
