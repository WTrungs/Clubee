package com.clubee.server.modules.event.dto;

import java.util.List;
import java.util.UUID;

public record InviteCandidateResponse(UUID id, String fullName, String departmentName,
	List<ScheduleConflictResponse> conflicts) {
}
