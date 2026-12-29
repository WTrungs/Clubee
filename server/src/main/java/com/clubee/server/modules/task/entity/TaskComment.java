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
@Table(name = "task_comment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TaskComment extends BaseEntity {

	@Column(name = "task_id", nullable = false, updatable = false)
	private UUID taskId;

	@Column(name = "author_id", nullable = false, updatable = false)
	private UUID authorId;

	@Column(name = "body", nullable = false, length = 2000, updatable = false)
	private String body;

	@Column(name = "hidden_by")
	private UUID hiddenBy;

	@Column(name = "hidden_at")
	private Instant hiddenAt;

	public static TaskComment create(UUID taskId, UUID authorId, String body) {
		TaskComment c = new TaskComment();
		c.taskId = taskId;
		c.authorId = authorId;
		c.body = body;
		return c;
	}

	public void hide(UUID actorId, Instant at) {
		this.hiddenBy = actorId;
		this.hiddenAt = at;
	}

	public boolean isHidden() {
		return hiddenAt != null;
	}

}
