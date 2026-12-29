package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.member.api.MemberStatus;
import java.time.Instant;

public record MemberStatusChangeResponse(
	Instant at,
	PersonRefResponse actor,
	MemberStatus fromStatus,
	MemberStatus toStatus,
	String reason) {
}
