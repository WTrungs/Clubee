package com.clubee.server.modules.recruitment.dto;

import java.util.List;

public record RecruitmentConfiguration(List<RecruitmentRequest.Quota> quotas, List<RecruitmentRequest.Round> rounds,
        List<RecruitmentRequest.Question> questions, List<RecruitmentRequest.Criterion> criteria) {
}
