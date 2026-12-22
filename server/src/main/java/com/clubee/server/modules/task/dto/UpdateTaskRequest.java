package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UpdateTaskRequest(
		UUID ownerId,
		List<UUID> collaboratorIds,
		Instant startAt,
		Instant dueAt,
		List<UUID> prerequisiteIds,
		String reason,
		Long version) {

	public UpdateTaskRequest {
		reason = reason == null ? "" : reason.strip();
	}

}
