package com.clubee.server.modules.report.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditHistoryQuery {
	List<Entry> positionsIn(UUID clubId);

	record Entry(UUID id, UUID actorId, String action, String reason, String beforeValue, String afterValue, Instant at) {
	}
}
