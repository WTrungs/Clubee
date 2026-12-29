package com.clubee.server.modules.task.api;

import java.util.Collection;

public record TaskProgress(long total, long assigned, long inProgress, long pendingReview, long done, long overdue) {

	public static final TaskProgress EMPTY = new TaskProgress(0, 0, 0, 0, 0, 0);

	public long open() {
		return assigned + inProgress + pendingReview;
	}

	public TaskProgress plus(TaskProgress other) {
		return new TaskProgress(total + other.total, assigned + other.assigned, inProgress + other.inProgress,
			pendingReview + other.pendingReview, done + other.done, overdue + other.overdue);
	}

	public static TaskProgress sum(Collection<TaskProgress> parts) {
		return parts.stream().reduce(EMPTY, TaskProgress::plus);
	}

}
