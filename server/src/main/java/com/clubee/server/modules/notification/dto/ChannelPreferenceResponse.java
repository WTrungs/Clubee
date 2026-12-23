package com.clubee.server.modules.notification.dto;

import com.clubee.server.modules.notification.api.NotificationCategory;

public record ChannelPreferenceResponse(NotificationCategory category, boolean email, boolean push) {
}
