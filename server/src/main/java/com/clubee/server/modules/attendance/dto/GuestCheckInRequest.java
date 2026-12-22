package com.clubee.server.modules.attendance.dto;

public record GuestCheckInRequest(String day) {

	public GuestCheckInRequest {
		day = day == null ? null : day.strip();
	}

}
