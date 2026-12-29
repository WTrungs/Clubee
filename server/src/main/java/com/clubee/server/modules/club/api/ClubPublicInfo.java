package com.clubee.server.modules.club.api;

import java.util.UUID;

public record ClubPublicInfo(
	UUID id,
	String name,
	String shortName,
	String field,
	String description,
	String logoUrl,
	String coverUrl,
	String contactEmail,
	String contactPhone,
	String contactUrl,
	boolean collectsStudentId) {
}
