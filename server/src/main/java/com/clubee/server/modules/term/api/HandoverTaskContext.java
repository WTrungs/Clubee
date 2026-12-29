package com.clubee.server.modules.term.api;

import java.util.List;
import java.util.UUID;

public interface HandoverTaskContext {
    List<HandoverSource.Revision> openEventTasks(UUID clubId, UUID eventId, List<UUID> subcommitteeIds);
}
