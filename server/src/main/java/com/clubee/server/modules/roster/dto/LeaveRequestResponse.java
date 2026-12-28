package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.roster.entity.LeaveRequestStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LeaveRequestResponse(
	UUID id,
	UUID membershipId,
	PersonRefResponse member,
	DepartmentRefResponse department,
	String reason,
	LeaveRequestStatus status,
	Instant createdAt,
	PersonRefResponse decidedBy,
	Instant decidedAt,
	String decisionNote,
	List<String> blockers,
	List<String> allowedActions,
	long version,
	boolean actionRequired) {
}
