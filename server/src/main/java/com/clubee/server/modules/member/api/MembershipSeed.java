package com.clubee.server.modules.member.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record MembershipSeed(
	UUID clubId,
	UUID accountId,
	MemberStatus status,
	LocalDate joinedOn,
	LocalDate leftOn,
	MainDepartment mainDepartment,
	Instant requestedAt,
	String introduction,
	String displayTitle,
	LocalDate onLeaveSince,
	String onLeaveReason,
	MembershipExit exitKind,
	String leaveReason,
	UUID approverId) {
}
