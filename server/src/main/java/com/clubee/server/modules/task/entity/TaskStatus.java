package com.clubee.server.modules.task.entity;

import java.util.Set;

public enum TaskStatus {
	ASSIGNED,
	IN_PROGRESS,
	PENDING_REVIEW,
	DONE,
	CANCELLED;

	public static final Set<TaskStatus> OPEN = Set.of(ASSIGNED, IN_PROGRESS, PENDING_REVIEW);

	public boolean isOpen() {
		return OPEN.contains(this);
	}
}
