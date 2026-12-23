package com.clubee.server.modules.task.repository;

import java.time.Instant;
import java.util.UUID;

public record TaskCompletion(UUID taskId, UUID ownerId, Instant dueAt, Instant doneAt) {
}
