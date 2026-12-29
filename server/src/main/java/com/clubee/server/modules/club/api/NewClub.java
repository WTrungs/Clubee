package com.clubee.server.modules.club.api;

import java.time.LocalDate;

public record NewClub(
	String name,
	String shortName,
	String field,
	String description,
	LocalDate foundedOn,
	String contactEmail,
	String contactPhone,
	String contactUrl,
	String rules,
	boolean collectsStudentId,
	boolean probationStep,
	boolean contributionLeaderboardEnabled) {

	public NewClub(String name, String shortName, String field, String description) {
		this(name, shortName, field, description, null, null, null, null, "", false, true, false);
	}

}
