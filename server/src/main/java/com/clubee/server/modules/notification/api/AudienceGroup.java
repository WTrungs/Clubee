package com.clubee.server.modules.notification.api;

import java.util.List;
import java.util.UUID;

public record AudienceGroup(AnnouncementAudienceKind kind, UUID scopeId, String label, List<UUID> recipients) {

	public AudienceGroup {
		recipients = List.copyOf(recipients);
	}

}
