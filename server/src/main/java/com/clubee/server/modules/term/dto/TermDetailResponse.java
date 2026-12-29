package com.clubee.server.modules.term.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.term.api.TermStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TermDetailResponse(UUID id, String name, LocalDate startOn, LocalDate endOn, TermStatus status,
		Instant createdAt, PersonName createdBy, Instant closedAt, List<DepartmentPlanEntryResponse> departmentPlan,
		UUID handoverId, Object handoverProgress, List<TermExtensionResponse> extensions, Integer positionsEndingWithTerm,
		List<String> allowedActions, long version) {
}
