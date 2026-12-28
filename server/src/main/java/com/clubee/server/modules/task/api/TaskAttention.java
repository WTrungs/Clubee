package com.clubee.server.modules.task.api;

public record TaskAttention(int toStart, int toReview) {

	public static final TaskAttention NONE = new TaskAttention(0, 0);

	public int total() {
		return toStart + toReview;
	}

}
