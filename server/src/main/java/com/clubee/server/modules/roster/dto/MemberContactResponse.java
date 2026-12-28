package com.clubee.server.modules.roster.dto;

public record MemberContactResponse(String email, String phone) {

	@Override
	public String toString() {
		return "MemberContactResponse[]";
	}

}
