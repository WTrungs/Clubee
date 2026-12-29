package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.member.api.MembershipExit;
import java.time.LocalDate;
import java.util.UUID;

public record PastMembershipResponse(
	UUID membershipId,
	LocalDate joinedOn,
	LocalDate leftOn,
	MembershipExit exitKind,
	String reason,
	String departmentName) {
}
