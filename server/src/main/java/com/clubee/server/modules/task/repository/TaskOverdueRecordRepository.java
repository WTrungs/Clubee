package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.TaskOverdueRecord;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface TaskOverdueRecordRepository extends Repository<TaskOverdueRecord, UUID> {

	TaskOverdueRecord save(TaskOverdueRecord record);

	List<TaskOverdueRecord> findByTaskIdOrderByRecordedAtDescIdDesc(UUID taskId);

	boolean existsByTaskIdAndDueAt(UUID taskId, Instant dueAt);

}
