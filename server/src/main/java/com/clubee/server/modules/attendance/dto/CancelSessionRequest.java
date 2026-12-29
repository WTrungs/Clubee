package com.clubee.server.modules.attendance.dto;

public record CancelSessionRequest(String reason, Long version) {

	public CancelSessionRequest {
		reason = reason == null ? "" : reason.strip();
	}

}
