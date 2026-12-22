package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TaskTimelineResponse(
		WorkloadScopeResponse scope,
		List<WorkloadScopeResponse> scopes,
		LocalDate from,
		LocalDate to,
		List<TimelineTaskItem> tasks) {

	public record TimelineTaskItem(
			UUID id,
			UUID clubId,
			String title,
			String scopeName,
			String status,
			TaskPersonRef owner,
			Instant startAt,
			Instant dueAt,
			boolean overdue,
			List<UUID> prerequisiteIds,
			long version,
			List<String> allowedActions) {
	}

}
