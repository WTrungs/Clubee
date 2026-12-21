package com.clubee.server.modules.account.dto;

public record NotificationChannelPreference(NotificationCategory category, Boolean email, Boolean push) {
}
