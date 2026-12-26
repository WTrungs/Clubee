package com.clubee.server.modules.term.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.term.dto.HandoverManagementResponse.*;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record HandoverDetailResponse(UUID id, Summary fromTerm, Summary toTerm, String status,
    Instant startedAt, PersonName startedBy, Instant completedAt, PersonName completedBy,
    List<Appointment> appointments, List<DepartmentOption> departmentOptions, Map<String, Object> counts,
    List<String> blockers, HandoverCompletionPreview completionPreview, List<String> allowedActions, long version,
    Map<String, Object> actionCounts) {
}
