package com.clubee.server.modules.task.dto;

import java.util.List;
import java.util.UUID;

public record TaskTransitionRequest(
		String action,
		Long version,
		String note,
		String comment,
		String reason,
		List<UUID> attachmentIds) {

	public TaskTransitionRequest {
		action = action == null ? "" : action.strip();
		note = note == null ? "" : note.strip();
		comment = comment == null ? "" : comment.strip();
		reason = reason == null ? "" : reason.strip();
		attachmentIds = attachmentIds == null ? List.of() : attachmentIds;
	}

}
