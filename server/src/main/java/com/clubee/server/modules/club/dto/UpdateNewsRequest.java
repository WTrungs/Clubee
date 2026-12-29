package com.clubee.server.modules.club.dto;

public record UpdateNewsRequest(String title, String body, Long version) {

	public UpdateNewsRequest {
		title = Texts.trimToEmpty(title);
		body = Texts.trimToEmpty(body);
	}

}
