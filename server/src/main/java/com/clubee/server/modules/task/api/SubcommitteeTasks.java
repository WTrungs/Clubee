package com.clubee.server.modules.task.api;

import java.util.Map;
import java.util.UUID;

public record SubcommitteeTasks(Map<UUID, TaskProgress> bySubcommittee, Map<UUID, TaskProgress> byOwner) {
}
