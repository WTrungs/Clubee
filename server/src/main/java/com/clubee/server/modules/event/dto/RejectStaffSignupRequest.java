package com.clubee.server.modules.event.dto;

public record RejectStaffSignupRequest(String reason) {

	public RejectStaffSignupRequest {
		reason = reason == null ? "" : reason.strip();
	}

}
