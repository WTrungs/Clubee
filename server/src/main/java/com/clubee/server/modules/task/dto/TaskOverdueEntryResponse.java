package com.clubee.server.modules.task.dto;

import java.time.Instant;

public record TaskOverdueEntryResponse(
		Instant dueAt,
		Instant flaggedAt) {

}
