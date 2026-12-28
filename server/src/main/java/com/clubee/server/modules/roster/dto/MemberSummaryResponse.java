package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.member.api.MemberStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MemberSummaryResponse(
	UUID membershipId,
	PersonRefResponse person,
	MemberStatus status,
	DepartmentRefResponse department,
	List<String> positionTitles,
	String displayTitle,
	LocalDate joinedOn,
	MemberContactResponse contact,
	String studentId,
	String facultyName,
	String className,
	long version) {
}
