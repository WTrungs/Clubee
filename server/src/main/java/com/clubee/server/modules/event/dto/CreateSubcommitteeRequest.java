package com.clubee.server.modules.event.dto;

import java.util.UUID;

public record CreateSubcommitteeRequest(String name, String description, Integer quota, UUID leadUserId) {

	public CreateSubcommitteeRequest {
		name = name == null ? "" : name.strip();
		description = description == null ? "" : description.strip();
	}

}
