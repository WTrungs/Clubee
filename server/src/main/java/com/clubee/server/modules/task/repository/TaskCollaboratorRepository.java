package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.TaskCollaborator;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface TaskCollaboratorRepository extends Repository<TaskCollaborator, UUID> {

	TaskCollaborator save(TaskCollaborator collaborator);

	List<TaskCollaborator> findByTaskId(UUID taskId);

	List<TaskCollaborator> findByTaskIdAndActiveTrue(UUID taskId);

	List<TaskCollaborator> findByTaskIdInAndActiveTrue(Collection<UUID> taskIds);

	List<TaskCollaborator> findByAccountIdAndActiveTrue(UUID accountId);

}
