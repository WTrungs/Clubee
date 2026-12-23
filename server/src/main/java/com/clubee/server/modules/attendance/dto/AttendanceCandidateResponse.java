package com.clubee.server.modules.attendance.dto;

import java.util.UUID;

public record AttendanceCandidateResponse(
		UUID id,
		String fullName,
		String departmentName) {

}
