package com.clubee.server.modules.account.dto;

import java.util.List;

public record UpdateNotificationPreferencesRequest(List<NotificationChannelPreference> categories, Long version) {
}
