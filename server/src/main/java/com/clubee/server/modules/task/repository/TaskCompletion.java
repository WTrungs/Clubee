package com.clubee.server.modules.task.repository;

import java.time.Instant;
import java.util.UUID;

public record TaskCompletion(UUID taskId, Instant dueAt, Instant doneAt) {
}
