package com.clubee.server.modules.task.api;

import java.time.LocalDate;
import java.util.UUID;

public interface TaskStatistics {

	TaskTally tallyOf(UUID clubId, UUID ownerId, LocalDate from, LocalDate to);

}
