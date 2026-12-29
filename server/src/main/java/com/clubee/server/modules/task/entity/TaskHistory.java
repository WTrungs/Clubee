package com.clubee.server.modules.task.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "task_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TaskHistory extends BaseEntity {

	@Column(name = "task_id", nullable = false, updatable = false)
	private UUID taskId;

	@Column(name = "actor_id", nullable = false, updatable = false)
	private UUID actorId;

	@Enumerated(EnumType.STRING)
	@Column(name = "from_status", length = 25, updatable = false)
	private TaskStatus fromStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "to_status", nullable = false, length = 25, updatable = false)
	private TaskStatus toStatus;

	@Column(name = "note", length = 3000, updatable = false)
	private String note;

	@Column(name = "at", nullable = false, updatable = false)
	private Instant at;

	public static TaskHistory of(
			UUID taskId, UUID actorId, TaskStatus fromStatus, TaskStatus toStatus, String note, Instant at) {
		TaskHistory h = new TaskHistory();
		h.taskId = taskId;
		h.actorId = actorId;
		h.fromStatus = fromStatus;
		h.toStatus = toStatus;
		h.note = note;
		h.at = at;
		return h;
	}

}
