package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.member.api.MemberStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MyMembershipResponse(
	UUID membershipId,
	MemberStatus status,
	DepartmentRefResponse department,
	LocalDate joinedOn,
	LeaveRequestResponse leaveRequest,
	List<String> leaveBlockers,
	List<ResignBlockerResponse> resignBlockers,
	List<String> allowedActions,
	long version) {
}
