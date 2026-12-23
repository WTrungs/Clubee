package com.clubee.server.modules.event.api;

import java.util.UUID;

public interface EventReportQuery {

	EventReportAccess requireAccess(UUID clubId, UUID eventId, UUID viewerId);

	EventReportSource sourceOf(EventReportAccess access);

}
