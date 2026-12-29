package com.clubee.server.modules.event.dto;

public record RemoveCoHostRequest(
		String reason,
		Long version) {

	public RemoveCoHostRequest {
		reason = reason == null ? "" : reason.strip();
	}

}
