package com.clubee.server.modules.notification.api;

import java.util.Objects;
import java.util.UUID;

public record Notice(UUID clubId, NotificationCategory category, String title, String body,
	NotificationTarget target, UUID actorId) {

	public Notice {
		Objects.requireNonNull(category, "category");
		Objects.requireNonNull(title, "title");
		body = body == null ? "" : body;
	}

}
