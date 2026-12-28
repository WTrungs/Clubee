package com.clubee.server.modules.club.api;

import java.time.LocalDate;
import java.util.UUID;

public record ClubMembershipPolicy(
	UUID clubId,
	String name,
	String shortName,
	LocalDate foundedOn,
	boolean dissolved,
	boolean collectsStudentId,
	boolean probationStep,
	int inviteLinkDays) {
}
