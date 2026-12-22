package com.clubee.server.modules.task.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "task_prerequisite")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TaskPrerequisite extends BaseEntity {

	@Column(name = "task_id", nullable = false, updatable = false)
	private UUID taskId;

	@Column(name = "prerequisite_task_id", nullable = false, updatable = false)
	private UUID prerequisiteTaskId;

	@Column(name = "active", nullable = false)
	private boolean active;

	public static TaskPrerequisite of(UUID taskId, UUID prerequisiteTaskId) {
		TaskPrerequisite p = new TaskPrerequisite();
		p.taskId = taskId;
		p.prerequisiteTaskId = prerequisiteTaskId;
		p.active = true;
		return p;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

}
