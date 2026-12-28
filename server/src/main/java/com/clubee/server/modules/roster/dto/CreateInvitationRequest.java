package com.clubee.server.modules.roster.dto;

public record CreateInvitationRequest(String kind, String email) {

	@Override
	public String toString() {
		return "CreateInvitationRequest[kind=" + kind + "]";
	}

}
