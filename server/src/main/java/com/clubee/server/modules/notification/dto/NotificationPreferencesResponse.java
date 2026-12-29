package com.clubee.server.modules.notification.dto;

import java.time.Instant;
import java.util.List;

public record NotificationPreferencesResponse(List<ChannelPreferenceResponse> categories, Instant updatedAt,
	long version) {
}
