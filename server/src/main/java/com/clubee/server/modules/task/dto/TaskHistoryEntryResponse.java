package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.util.UUID;

public record TaskHistoryEntryResponse(
		UUID id,
		Instant at,
		TaskPersonRef actor,
		String fromStatus,
		String toStatus,
		String note) {

}
