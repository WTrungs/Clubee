package com.clubee.server.modules.task.dto;

import java.util.List;
import java.util.UUID;

public record CreateTaskCommentRequest(String body, List<UUID> attachmentIds) {

	public CreateTaskCommentRequest {
		body = body == null ? "" : body.strip();
		attachmentIds = attachmentIds == null ? List.of() : attachmentIds;
	}

}
