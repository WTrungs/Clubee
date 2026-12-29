package com.clubee.server.modules.report.dto;

import com.clubee.server.modules.member.api.MemberStatus;
import java.time.LocalDate;
import java.util.UUID;

public record ClubHistoryEntryResponse(UUID clubId, String clubName, MemberStatus status, String departmentName,
	LocalDate joinedOn, LocalDate leftOn) {
}
