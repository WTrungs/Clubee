package com.clubee.server.modules.recruitment.dto;

import java.util.List;
import java.util.UUID;

public record RecruitmentConfiguration(List<RecruitmentRequest.Quota> quotas, List<RecruitmentRequest.Round> rounds,
        List<RecruitmentRequest.Question> questions, List<RecruitmentRequest.Criterion> criteria) {
    public String roundName(UUID roundId) {
        return rounds.stream().filter(round -> round.id().equals(roundId)).findFirst().map(RecruitmentRequest.Round::name).orElse("Vòng");
    }
}
