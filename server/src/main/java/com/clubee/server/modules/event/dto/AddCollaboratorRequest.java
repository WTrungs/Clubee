package com.clubee.server.modules.event.dto;

public record AddCollaboratorRequest(String email) {

	public AddCollaboratorRequest {
		email = email == null ? "" : email.strip().toLowerCase();
	}

}
