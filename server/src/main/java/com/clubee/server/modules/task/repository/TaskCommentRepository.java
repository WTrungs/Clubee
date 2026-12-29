package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.TaskComment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface TaskCommentRepository extends Repository<TaskComment, UUID> {

	TaskComment save(TaskComment comment);

	Optional<TaskComment> findByIdAndTaskId(UUID id, UUID taskId);

	List<TaskComment> findByTaskIdOrderByCreatedAtAscIdAsc(UUID taskId);

}
