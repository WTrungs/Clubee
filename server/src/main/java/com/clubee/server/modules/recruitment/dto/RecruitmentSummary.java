package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import java.time.Instant;
import java.util.UUID;

public record RecruitmentSummary(UUID id, String name, Instant opensAt, Instant closesAt, RecruitmentStatus status,
        int quotaTotal, int roundCount, long applicationCount, long actionCount) {
}
