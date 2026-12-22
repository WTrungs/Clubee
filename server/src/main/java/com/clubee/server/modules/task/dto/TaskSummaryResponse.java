package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TaskSummaryResponse(
		UUID id,
		UUID clubId,
		String clubName,
		String title,
		TaskScopeRef scope,
		TaskPersonRef assigner,
		TaskPersonRef owner,
		List<TaskPersonRef> collaborators,
		Instant startAt,
		Instant dueAt,
		List<UUID> prerequisiteIds,
		int openPrerequisiteCount,
		String priority,
		String status,
		boolean overdue,
		boolean dueSoon,
		boolean actionRequired,
		List<String> allowedActions,
		long version) {

}
