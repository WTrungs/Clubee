package com.clubee.server.modules.notification.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SentAnnouncementResponse(UUID id, UUID clubId, String clubName, String title, String audienceLabel,
	Instant createdAt, long recipientCount, long readCount, boolean pinned, List<String> allowedActions) {
}
