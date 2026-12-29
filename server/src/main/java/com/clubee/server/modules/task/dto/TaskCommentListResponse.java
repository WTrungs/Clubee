package com.clubee.server.modules.task.dto;

import java.util.List;

public record TaskCommentListResponse(
		List<TaskCommentResponse> comments,
		boolean canComment) {

}
