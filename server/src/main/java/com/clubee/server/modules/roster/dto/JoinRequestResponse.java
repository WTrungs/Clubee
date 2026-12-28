package com.clubee.server.modules.roster.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record JoinRequestResponse(
	UUID membershipId,
	PersonRefResponse applicant,
	MemberContactResponse contact,
	String studentId,
	String facultyName,
	String className,
	String introduction,
	Instant requestedAt,
	PersonRefResponse invitedBy,
	List<PastMembershipResponse> pastMemberships,
	List<String> allowedActions,
	long version,
	boolean actionRequired) {

	@Override
	public String toString() {
		return "JoinRequestResponse[membershipId=" + membershipId + "]";
	}

}
