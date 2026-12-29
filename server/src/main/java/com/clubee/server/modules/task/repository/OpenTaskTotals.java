package com.clubee.server.modules.task.repository;

import java.util.UUID;

public record OpenTaskTotals(UUID ownerId, long open, long overdue) {
}
