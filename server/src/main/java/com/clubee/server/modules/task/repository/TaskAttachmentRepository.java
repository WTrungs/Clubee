package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.TaskAttachment;
import com.clubee.server.modules.task.entity.TaskAttachmentKind;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface TaskAttachmentRepository extends Repository<TaskAttachment, UUID> {

	TaskAttachment save(TaskAttachment attachment);

	Optional<TaskAttachment> findByIdAndTaskId(UUID id, UUID taskId);

	List<TaskAttachment> findByTaskIdAndKindOrderByCreatedAtAscIdAsc(UUID taskId, TaskAttachmentKind kind);

	List<TaskAttachment> findByIdInAndTaskIdAndUploadedByAndKind(
		Collection<UUID> ids, UUID taskId, UUID uploadedBy, TaskAttachmentKind kind);

	List<TaskAttachment> findByCommentIdInOrderByCreatedAtAscIdAsc(Collection<UUID> commentIds);

}
