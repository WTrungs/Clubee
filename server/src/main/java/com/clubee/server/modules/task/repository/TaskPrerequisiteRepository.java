package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.TaskPrerequisite;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface TaskPrerequisiteRepository extends Repository<TaskPrerequisite, UUID> {

	TaskPrerequisite save(TaskPrerequisite prerequisite);

	List<TaskPrerequisite> findByTaskId(UUID taskId);

	List<TaskPrerequisite> findByTaskIdAndActiveTrue(UUID taskId);

	List<TaskPrerequisite> findByTaskIdInAndActiveTrue(Collection<UUID> taskIds);

	List<TaskPrerequisite> findByPrerequisiteTaskIdAndActiveTrue(UUID prerequisiteTaskId);

}
