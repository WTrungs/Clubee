package com.clubee.server.modules.attendance.dto;

public record CloseAttendanceRequest(String action, Long version, String day) {

	public CloseAttendanceRequest {
		action = action == null ? "" : action.strip();
		day = day == null ? null : day.strip();
	}

}
