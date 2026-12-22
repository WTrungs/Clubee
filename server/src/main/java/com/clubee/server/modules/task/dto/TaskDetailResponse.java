package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TaskDetailResponse(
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
		long version,
		String description,
		TaskSubmissionResponse submission,
		String reviewComment,
		String readOnlyReason,
		String cancelReason,
		List<TaskLinkResponse> prerequisites,
		List<TaskLinkResponse> dependents,
		List<TaskHistoryEntryResponse> history,
		List<TaskChangeEntryResponse> changes,
		List<TaskOverdueEntryResponse> overdueHistory,
		Instant createdAt) {

}
