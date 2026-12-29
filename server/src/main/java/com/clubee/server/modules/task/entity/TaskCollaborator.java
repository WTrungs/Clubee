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
@Table(name = "task_collaborator")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TaskCollaborator extends BaseEntity {

	@Column(name = "task_id", nullable = false, updatable = false)
	private UUID taskId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "active", nullable = false)
	private boolean active;

	public static TaskCollaborator of(UUID taskId, UUID accountId) {
		TaskCollaborator c = new TaskCollaborator();
		c.taskId = taskId;
		c.accountId = accountId;
		c.active = true;
		return c;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

}
