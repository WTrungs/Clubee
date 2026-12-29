package com.clubee.server.modules.event.dto;

import java.util.UUID;

public record SetSubcommitteeLeadRequest(UUID userId, String reason) {

	public SetSubcommitteeLeadRequest {
		reason = reason == null ? "" : reason.strip();
	}

}
