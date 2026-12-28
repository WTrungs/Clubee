package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RecruitmentResponse(UUID id, String name, Instant opensAt, Instant closesAt, String status,
        int quotaTotal, int roundCount, Long applicationCount, Long actionCount, String description,
        List<Quota> quotas, List<RecruitmentRequest.Round> rounds, List<RecruitmentRequest.Question> questions,
        List<PersonName> judges, List<RecruitmentRequest.Criterion> criteria, boolean criteriaLocked,
        PersonName createdBy, Instant createdAt, boolean structureLocked, List<Object> roundStats,
        Instant finalizedAt, Integer responseDays, List<Object> departmentResults, Instant closedAt,
        List<String> allowedActions, long version) {
    public record Quota(UUID departmentId, String departmentName, int quota) {
    }
}
