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
@Table(name = "task_change")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TaskChange extends BaseEntity {

	@Column(name = "task_id", nullable = false, updatable = false)
	private UUID taskId;

	@Column(name = "actor_id", nullable = false, updatable = false)
	private UUID actorId;

	@Enumerated(EnumType.STRING)
	@Column(name = "field", nullable = false, length = 30, updatable = false)
	private TaskChangeField field;

	@Column(name = "from_value", nullable = false, updatable = false, columnDefinition = "TEXT")
	private String fromValue;

	@Column(name = "to_value", nullable = false, updatable = false, columnDefinition = "TEXT")
	private String toValue;

	@Column(name = "reason", nullable = false, length = 500, updatable = false)
	private String reason;

	@Column(name = "at", nullable = false, updatable = false)
	private Instant at;

	public static TaskChange of(
			UUID taskId,
			UUID actorId,
			TaskChangeField field,
			String fromValue,
			String toValue,
			String reason,
			Instant at) {
		TaskChange ch = new TaskChange();
		ch.taskId = taskId;
		ch.actorId = actorId;
		ch.field = field;
		ch.fromValue = fromValue;
		ch.toValue = toValue;
		ch.reason = reason;
		ch.at = at;
		return ch;
	}

}
