package com.clubee.server.modules.account.dto;

import java.time.Instant;
import java.util.List;

public record NotificationPreferencesResponse(List<NotificationChannelPreference> categories, Instant updatedAt,
		long version) {
}
