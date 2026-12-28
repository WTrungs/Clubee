package com.clubee.server.modules.account.api;

import java.time.Instant;
import java.time.LocalDate;

public record NewAccount(
	String email,
	String fullName,
	String rawPassword,
	Kind kind,
	String phone,
	LocalDate birthDate,
	Instant lastLoginAt,
	StudentInfo studentInfo) {

	public NewAccount(String email, String fullName, String rawPassword, Kind kind) {
		this(email, fullName, rawPassword, kind, null, null, null, null);
	}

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
