package com.clubee.server.modules.notification.dto;

import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import java.util.UUID;

public record AnnouncementAudienceResponse(AnnouncementAudienceKind kind, UUID scopeId, String label,
	long recipientCount) {
}
