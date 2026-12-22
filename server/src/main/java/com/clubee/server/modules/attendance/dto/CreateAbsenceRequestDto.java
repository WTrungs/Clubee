package com.clubee.server.modules.attendance.dto;

public record CreateAbsenceRequestDto(String reason) {

	public CreateAbsenceRequestDto {
		reason = reason == null ? "" : reason.strip();
	}

}
