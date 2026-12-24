package com.clubee.server.modules.task.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface TaskProvisioning {

	UUID createTaskIfMissing(SeedTask spec);

	void addCollaboratorsIfMissing(UUID taskId, List<UUID> accountIds);

	void addPrerequisiteIfMissing(UUID taskId, UUID prerequisiteTaskId);

	void addCommentIfMissing(UUID taskId, UUID authorId, String body, UUID hiddenBy, Instant hiddenAt);

	void addOverdueRecordIfMissing(UUID taskId, Instant dueAt, Instant recordedAt);

	record SeedTask(
		UUID clubId,
		String clubName,
		String scopeType,
		UUID scopeId,
		String title,
		String description,
		UUID assignerId,
		UUID ownerId,
		Instant startAt,
		Instant dueAt,
		String priority,
		String status,
		String submissionNote,
		Instant submittedAt,
		String reviewComment,
		Instant doneAt,
		String cancelReason,
		Instant createdAt) {
	}

}
