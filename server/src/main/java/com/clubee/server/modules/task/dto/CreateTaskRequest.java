package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CreateTaskRequest(
		String scopeType,
		UUID scopeId,
		String title,
		String description,
		UUID ownerId,
		List<UUID> collaboratorIds,
		Instant startAt,
		Instant dueAt,
		List<UUID> prerequisiteIds,
		String priority) {

	public CreateTaskRequest {
		scopeType = scopeType == null ? "" : scopeType.strip();
		title = title == null ? "" : title.strip();
		description = description == null ? "" : description.strip();
		priority = priority == null ? "" : priority.strip();
		collaboratorIds = collaboratorIds == null ? List.of() : collaboratorIds;
		prerequisiteIds = prerequisiteIds == null ? List.of() : prerequisiteIds;
	}

}
