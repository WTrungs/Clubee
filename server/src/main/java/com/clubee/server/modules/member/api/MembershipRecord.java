package com.clubee.server.modules.member.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record MembershipRecord(
	UUID id,
	UUID clubId,
	UUID accountId,
	MemberStatus status,
	LocalDate joinedOn,
	LocalDate leftOn,
	UUID mainDepartmentId,
	String introduction,
	Instant requestedAt,
	String displayTitle,
	String internalNote,
	MembershipExit exitKind,
	String leaveReason,
	UUID invitationId,
	long version) {

	public boolean hasJoined() {
		return joinedOn != null;
	}

}
