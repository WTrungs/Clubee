package com.clubee.server.modules.recruitment.dto;

import java.time.Instant;
import java.util.UUID;

public record RecruitmentSummary(UUID id, String name, Instant opensAt, Instant closesAt, String status,
        int quotaTotal, int roundCount, Long applicationCount, Long actionCount) {
}
