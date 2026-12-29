package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.TaskChange;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface TaskChangeRepository extends Repository<TaskChange, UUID> {

	TaskChange save(TaskChange change);

	List<TaskChange> findByTaskIdOrderByAtDescIdDesc(UUID taskId);

}
