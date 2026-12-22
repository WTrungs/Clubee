package com.clubee.server.modules.task.dto;

import java.util.UUID;

public record TimelineExportRequest(
		String format,
		String scopeType,
		UUID scopeId,
		String from,
		String to,
		String status,
		UUID ownerId,
		boolean overdue) {

}
