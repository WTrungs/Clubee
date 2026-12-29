package com.clubee.server.modules.task.service;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

record TaskBefore(
		UUID ownerId,
		Set<UUID> collaboratorIds,
		Instant startAt,
		Instant dueAt,
		boolean prerequisitesChanged) {
}
