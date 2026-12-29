package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.TaskStatus;
import java.util.UUID;

public record SubcommitteeTaskCount(UUID subcommitteeId, UUID ownerId, TaskStatus status, long total, long pastDue) {
}
