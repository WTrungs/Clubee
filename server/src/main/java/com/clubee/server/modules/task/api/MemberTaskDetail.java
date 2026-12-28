package com.clubee.server.modules.task.api;

import java.time.Instant;
import java.util.UUID;

public record MemberTaskDetail(
	UUID id,
	String title,
	UUID ownerId,
	UUID assignerId,
	String status,
	Progress progress,
	Instant dueAt,
	boolean overdue,
	UUID scopeId) {

	public enum Progress {
		OPEN, DONE, CANCELLED
	}

}
