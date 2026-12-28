package com.clubee.server.modules.task.service;

import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskStatus;
import java.util.UUID;

final class TaskAttentionRules {

	private TaskAttentionRules() {
	}

	static boolean awaits(Task task, UUID accountId) {
		return awaitsOwner(task, accountId) || awaitsReview(task, accountId);
	}

	static boolean awaitsOwner(Task task, UUID accountId) {
		return task.getStatus() == TaskStatus.ASSIGNED && task.getOwnerId().equals(accountId);
	}

	static boolean awaitsReview(Task task, UUID accountId) {
		return task.getStatus() == TaskStatus.PENDING_REVIEW && task.getAssignerId().equals(accountId);
	}

}
