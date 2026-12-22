package com.clubee.server.modules.event.dto;

import java.util.UUID;

public record EventTransitionRequest(
		String action,
		Long version,
		UUID leadUserId,
		String reason) {

	public EventTransitionRequest {
		action = action == null ? "" : action.strip();
		reason = reason == null ? "" : reason.strip();
	}

}
