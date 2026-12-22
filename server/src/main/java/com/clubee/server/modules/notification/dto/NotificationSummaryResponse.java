package com.clubee.server.modules.notification.dto;

import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.entity.NotificationKind;
import java.time.Instant;
import java.util.UUID;

public record NotificationSummaryResponse(UUID id, NotificationKind kind, NotificationCategory category, String title,
	UUID clubId, String clubName, Instant createdAt, Instant readAt, NotificationTarget target, boolean pinned) {
}
