package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.util.UUID;

public record TaskChangeEntryResponse(
		UUID id,
		Instant at,
		TaskPersonRef actor,
		String field,
		String fromValue,
		String toValue,
		String reason) {

}
