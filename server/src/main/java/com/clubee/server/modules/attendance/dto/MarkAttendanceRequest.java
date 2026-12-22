package com.clubee.server.modules.attendance.dto;

public record MarkAttendanceRequest(String status, Long version, String reason, String day) {

	public MarkAttendanceRequest {
		status = status == null ? "" : status.strip();
		reason = reason == null ? "" : reason.strip();
		day = day == null ? null : day.strip();
	}

}
