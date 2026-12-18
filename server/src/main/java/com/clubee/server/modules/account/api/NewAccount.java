package com.clubee.server.modules.account.api;

public record NewAccount(String email, String fullName, String rawPassword, Kind kind) {

	public enum Kind {
		ACTIVE_USER,
		ADMIN,
		LOCKED_USER,
		UNVERIFIED_USER
	}

	@Override
	public String toString() {
		return "NewAccount[kind=" + kind + "]";
	}

}
