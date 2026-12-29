package com.clubee.server.modules.notification.dto;

public record SendAnnouncementRequest(Audience audience, String title, String body, Object sendEmail) {

	public record Audience(String kind, Object scopeId) {
	}

}
