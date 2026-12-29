package com.clubee.server.modules.event.dto;

import java.util.UUID;

public record InviteCoHostRequest(
		UUID clubId,
		String message) {

	public InviteCoHostRequest {
		message = message == null ? "" : message.strip();
	}

}
