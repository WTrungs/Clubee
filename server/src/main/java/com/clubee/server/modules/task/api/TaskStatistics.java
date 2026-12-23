package com.clubee.server.modules.task.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface TaskStatistics {

	TaskTally tallyOf(UUID clubId, UUID ownerId, LocalDate from, LocalDate to);

	Map<UUID, TaskTally> talliesOf(UUID clubId, Collection<UUID> ownerIds, LocalDate from, LocalDate to);

	SubcommitteeTasks subcommitteeTasks(UUID clubId, Collection<UUID> subcommitteeIds);

}
