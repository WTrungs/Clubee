package com.clubee.server.modules.club.dto;

public record NewsRequest(String title, String body) {

	public NewsRequest {
		title = Texts.trimToEmpty(title);
		body = Texts.trimToEmpty(body);
	}

}
