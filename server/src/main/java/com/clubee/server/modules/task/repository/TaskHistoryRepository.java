package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.TaskHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface TaskHistoryRepository extends Repository<TaskHistory, UUID> {

	TaskHistory save(TaskHistory history);

	List<TaskHistory> findByTaskIdOrderByAtDescIdDesc(UUID taskId);

}
