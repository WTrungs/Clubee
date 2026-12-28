package com.clubee.server.modules.account.api;

import java.util.UUID;

public record AccountProfile(UUID id, String fullName, String email, String phone, StudentInfo studentInfo) {

	@Override
	public String toString() {
		return "AccountProfile[id=" + id + "]";
	}

}
