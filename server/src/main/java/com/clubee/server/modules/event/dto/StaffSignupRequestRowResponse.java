package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.UUID;

public record StaffSignupRequestRowResponse(
		UUID id,
		UUID subcommitteeId,
		String subcommitteeName,
		EventPersonRef person,
		String departmentName,
		int memberCount,
		Integer quota,
		String note,
		String status,
		Instant createdAt,
		EventPersonRef decidedBy,
		Instant decidedAt,
		String reason) {

}
