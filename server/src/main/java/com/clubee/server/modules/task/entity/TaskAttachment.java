package com.clubee.server.modules.task.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "task_attachment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TaskAttachment extends BaseEntity {

	@Column(name = "task_id", nullable = false, updatable = false)
	private UUID taskId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "file_id", nullable = false, updatable = false)
	private UUID fileId;

	@Column(name = "file_name", nullable = false, length = 255, updatable = false)
	private String fileName;

	@Column(name = "content_type", nullable = false, length = 100, updatable = false)
	private String contentType;

	@Column(name = "size_bytes", nullable = false, updatable = false)
	private long sizeBytes;

	@Column(name = "uploaded_by", nullable = false, updatable = false)
	private UUID uploadedBy;

	@Enumerated(EnumType.STRING)
	@Column(name = "kind", nullable = false, length = 20)
	private TaskAttachmentKind kind;

	@Column(name = "comment_id")
	private UUID commentId;

	public static TaskAttachment upload(
			UUID taskId,
			UUID clubId,
			UUID fileId,
			String fileName,
			String contentType,
			long sizeBytes,
			UUID uploadedBy) {
		TaskAttachment a = new TaskAttachment();
		a.taskId = taskId;
		a.clubId = clubId;
		a.fileId = fileId;
		a.fileName = fileName;
		a.contentType = contentType;
		a.sizeBytes = sizeBytes;
		a.uploadedBy = uploadedBy;
		a.kind = TaskAttachmentKind.PENDING;
		return a;
	}

	public void attachToSubmission() {
		this.kind = TaskAttachmentKind.SUBMISSION;
	}

	public void attachToComment(UUID commentId) {
		this.kind = TaskAttachmentKind.COMMENT;
		this.commentId = commentId;
	}

}
