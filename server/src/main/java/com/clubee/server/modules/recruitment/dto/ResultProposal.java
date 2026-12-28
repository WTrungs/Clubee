package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.recruitment.entity.FinalDecision;
import java.util.List;
import java.util.UUID;

public record ResultProposal(List<String> blockers, List<RecruitmentResponse.Quota> quotas, List<Row> rows, int defaultResponseDays, long version) {
    public record Row(ApplicationSummary application, Integer rank, FinalDecision decision, UUID departmentId, Integer reserveOrder) {
    }
}
