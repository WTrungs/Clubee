package com.clubee.server.modules.task.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "club_task")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Task extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "club_name", nullable = false, length = 150)
	private String clubName;

	@Enumerated(EnumType.STRING)
	@Column(name = "scope_type", nullable = false, length = 20, updatable = false)
	private TaskScopeType scopeType;

	@Column(name = "scope_id", updatable = false)
	private UUID scopeId;

	@Column(name = "title", nullable = false, length = 200)
	private String title;

	@Column(name = "description", nullable = false, length = 5000)
	private String description;

	@Column(name = "assigner_id", nullable = false)
	private UUID assignerId;

	@Column(name = "owner_id", nullable = false)
	private UUID ownerId;

	@Column(name = "start_at", nullable = false)
	private Instant startAt;

	@Column(name = "due_at", nullable = false)
	private Instant dueAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "priority", nullable = false, length = 20)
	private TaskPriority priority;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 25)
	private TaskStatus status;

	@Column(name = "submission_note", length = 3000)
	private String submissionNote;

	@Column(name = "submitted_at")
	private Instant submittedAt;

	@Column(name = "review_comment", length = 1000)
	private String reviewComment;

	@Column(name = "cancel_reason", length = 500)
	private String cancelReason;

	@Column(name = "search_text", nullable = false)
	private String searchText;

	@Column(name = "reminded_for")
	private Instant remindedFor;

	@Column(name = "overdue_handled_for")
	private Instant overdueHandledFor;

	public static Task create(
			UUID clubId,
			String clubName,
			TaskScopeType scopeType,
			UUID scopeId,
			String title,
			String description,
			UUID assignerId,
			UUID ownerId,
			Instant startAt,
			Instant dueAt,
			TaskPriority priority) {
		Task task = new Task();
		task.clubId = clubId;
		task.clubName = clubName;
		task.scopeType = scopeType;
		task.scopeId = scopeId;
		task.title = title;
		task.description = description;
		task.assignerId = assignerId;
		task.ownerId = ownerId;
		task.startAt = startAt;
		task.dueAt = dueAt;
		task.priority = priority;
		task.status = TaskStatus.ASSIGNED;
		task.searchText = TaskSearchText.normalize(title + " " + description);
		return task;
	}

	public void updateAssignment(UUID ownerId, Instant startAt, Instant dueAt) {
		this.ownerId = ownerId;
		this.startAt = startAt;
		this.dueAt = dueAt;
	}

	public void changeOwner(UUID ownerId) {
		this.ownerId = Objects.requireNonNull(ownerId);
	}

	public void changeAssigner(UUID assignerId) {
		this.assignerId = Objects.requireNonNull(assignerId);
	}

	public void start() {
		this.status = TaskStatus.IN_PROGRESS;
	}

	public void submit(String note, Instant at) {
		this.status = TaskStatus.PENDING_REVIEW;
		this.submissionNote = note;
		this.submittedAt = at;
		this.reviewComment = null;
	}

	public void approve(String comment) {
		this.status = TaskStatus.DONE;
		this.reviewComment = comment;
	}

	public void requestChanges(String comment) {
		this.status = TaskStatus.IN_PROGRESS;
		this.reviewComment = comment;
	}

	public void cancel(String reason) {
		this.status = TaskStatus.CANCELLED;
		this.cancelReason = reason;
	}

	public void markReminded() {
		this.remindedFor = this.dueAt;
	}

	public boolean isOverdue(Instant now) {
		return status.isOpen() && now.isAfter(dueAt);
	}

}
