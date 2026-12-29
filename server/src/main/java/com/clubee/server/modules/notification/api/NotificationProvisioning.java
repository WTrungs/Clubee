package com.clubee.server.modules.notification.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface NotificationProvisioning {

	void addSystemNotificationIfMissing(Notice notice, List<RecipientSeed> recipients);

	void addManualAnnouncementIfMissing(Notice notice, AnnouncementAudienceKind audienceKind, UUID audienceScopeId,
		String audienceLabel, UUID pinnedBy, Instant pinnedAt, List<RecipientSeed> recipients);

	void seedPreferenceIfMissing(UUID accountId, Map<String, Object> channels);

	record RecipientSeed(UUID accountId, Instant readAt) {
	}

}
