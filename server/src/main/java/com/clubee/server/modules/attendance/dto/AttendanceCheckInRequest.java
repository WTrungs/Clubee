package com.clubee.server.modules.attendance.dto;

public record AttendanceCheckInRequest(String code, String day) {

	public AttendanceCheckInRequest {
		code = code == null ? "" : code.strip();
	}

}
