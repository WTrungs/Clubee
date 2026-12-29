package com.clubee.server.modules.roster.dto;

public record CreateJoinRequest(String introduction, String invitationToken) {

	@Override
	public String toString() {
		return "CreateJoinRequest[invited=" + (invitationToken != null) + "]";
	}

}
