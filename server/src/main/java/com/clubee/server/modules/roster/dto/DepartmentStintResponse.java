package com.clubee.server.modules.roster.dto;

import java.time.LocalDate;

public record DepartmentStintResponse(
	DepartmentRefResponse department,
	LocalDate fromOn,
	LocalDate toOn,
	PersonRefResponse changedBy) {
}
