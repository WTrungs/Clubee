package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TaskCommentResponse(
		UUID id,
		TaskPersonRef author,
		String body,
		List<TaskFileRef> attachments,
		Instant createdAt,
		HiddenInfo hidden,
		List<String> allowedActions) {

	public record HiddenInfo(TaskPersonRef by, Instant at) {
	}

}
