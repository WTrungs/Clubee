package com.clubee.server.modules.notification.api;

import java.util.List;
import java.util.UUID;

public interface AnnouncementAudienceSource {

	AnnouncementAudienceKind kind();

	List<AudienceGroup> groupsFor(UUID clubId, UUID accountId);

	boolean contains(UUID clubId, UUID scopeId, UUID accountId);

}
