package com.clubee.server.modules.task.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "task_overdue_record")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TaskOverdueRecord extends BaseEntity {

	@Column(name = "task_id", nullable = false, updatable = false)
	private UUID taskId;

	@Column(name = "due_at", nullable = false, updatable = false)
	private Instant dueAt;

	@Column(name = "recorded_at", nullable = false, updatable = false)
	private Instant recordedAt;

	public static TaskOverdueRecord of(UUID taskId, Instant dueAt, Instant recordedAt) {
		TaskOverdueRecord record = new TaskOverdueRecord();
		record.taskId = taskId;
		record.dueAt = dueAt;
		record.recordedAt = recordedAt;
		return record;
	}

}
