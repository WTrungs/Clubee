package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.util.UUID;

public record TaskLinkResponse(
		UUID id,
		UUID clubId,
		String title,
		String status,
		boolean canOpen,
		String scopeName,
		TaskPersonRef owner,
		Instant dueAt,
		boolean overdue) {

}
