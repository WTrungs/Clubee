package com.clubee.server.modules.notification.dto;

import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.entity.NotificationKind;
import java.time.Instant;
import java.util.UUID;

public record NotificationDetailResponse(UUID id, NotificationKind kind, NotificationCategory category, String title,
	UUID clubId, String clubName, Instant createdAt, Instant readAt, NotificationTarget target, boolean pinned,
	String body, PersonRefResponse sender) {

	public static NotificationDetailResponse of(NotificationSummaryResponse summary, String body,
		PersonRefResponse sender) {
		return new NotificationDetailResponse(summary.id(), summary.kind(), summary.category(), summary.title(),
			summary.clubId(), summary.clubName(), summary.createdAt(), summary.readAt(), summary.target(),
			summary.pinned(), body, sender);
	}

}
