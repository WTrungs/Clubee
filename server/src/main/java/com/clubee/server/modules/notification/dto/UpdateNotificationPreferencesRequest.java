package com.clubee.server.modules.notification.dto;

import java.util.List;

public record UpdateNotificationPreferencesRequest(List<Channel> categories, Long version) {

	public record Channel(String category, Object email, Object push) {
	}

}
