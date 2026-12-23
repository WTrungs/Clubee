package com.clubee.server.modules.document.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "club_document")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClubDocument extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "title", nullable = false, length = 150)
	private String title;

	@Column(name = "description", nullable = false, length = 1000)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(name = "owner_type", nullable = false, length = 20, updatable = false)
	private DocumentOwnerType ownerType;

	@Column(name = "owner_id", updatable = false)
	private UUID ownerId;

	@Column(name = "owner_name", nullable = false, length = 150)
	private String ownerName;

	@Column(name = "term_id", updatable = false)
	private UUID termId;

	@Column(name = "term_name", length = 120, updatable = false)
	private String termName;

	@Enumerated(EnumType.STRING)
	@Column(name = "visibility", nullable = false, length = 20)
	private DocumentVisibility visibility;

	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;

	@Column(name = "current_version", nullable = false)
	private int currentVersion;

	@Column(name = "file_id", nullable = false)
	private UUID fileId;

	@Column(name = "file_name", nullable = false, length = 255)
	private String fileName;

	@Column(name = "file_size", nullable = false)
	private long fileSize;

	@Column(name = "content_type", nullable = false, length = 120)
	private String contentType;

	@Column(name = "uploaded_by", nullable = false)
	private UUID uploadedBy;

	@Column(name = "uploaded_by_name", nullable = false, length = 120)
	private String uploadedByName;

	@Column(name = "uploaded_at", nullable = false)
	private Instant uploadedAt;

	@Column(name = "hidden_by")
	private UUID hiddenBy;

	@Column(name = "hidden_by_name", length = 120)
	private String hiddenByName;

	@Column(name = "hidden_at")
	private Instant hiddenAt;

	@Column(name = "hidden_reason", length = 500)
	private String hiddenReason;

	@Column(name = "search_text", nullable = false, length = 600)
	private String searchText;

	public static ClubDocument create(
			UUID clubId,
			String title,
			String description,
			DocumentOwnerType ownerType,
			UUID ownerId,
			String ownerName,
			UUID termId,
			String termName,
			DocumentVisibility visibility,
			UUID createdBy,
			String createdByName,
			UUID fileId,
			String fileName,
			long fileSize,
			String contentType,
			Instant uploadedAt,
			List<String> tags) {
		ClubDocument doc = new ClubDocument();
		doc.clubId = clubId;
		doc.title = title;
		doc.description = description == null ? "" : description;
		doc.ownerType = ownerType;
		doc.ownerId = ownerId;
		doc.ownerName = ownerName;
		doc.termId = termId;
		doc.termName = termName;
		doc.visibility = visibility;
		doc.createdBy = createdBy;
		doc.currentVersion = 1;
		doc.fileId = fileId;
		doc.fileName = fileName;
		doc.fileSize = fileSize;
		doc.contentType = contentType;
		doc.uploadedBy = createdBy;
		doc.uploadedByName = createdByName;
		doc.uploadedAt = uploadedAt;
		doc.searchText = DocumentSearchText.build(title, fileName, tags);
		return doc;
	}

	public int applyNewVersion(
			UUID fileId,
			String fileName,
			long fileSize,
			String contentType,
			UUID uploadedBy,
			String uploadedByName,
			Instant uploadedAt,
			List<String> tags) {
		this.currentVersion += 1;
		this.fileId = fileId;
		this.fileName = fileName;
		this.fileSize = fileSize;
		this.contentType = contentType;
		this.uploadedBy = uploadedBy;
		this.uploadedByName = uploadedByName;
		this.uploadedAt = uploadedAt;
		this.searchText = DocumentSearchText.build(this.title, fileName, tags);
		return this.currentVersion;
	}

	public boolean isHidden() {
		return hiddenAt != null;
	}

	public void hide(UUID actorId, String actorName, String reason, Instant at) {
		this.hiddenBy = actorId;
		this.hiddenByName = actorName;
		this.hiddenReason = reason;
		this.hiddenAt = at;
	}

	public void restore() {
		this.hiddenBy = null;
		this.hiddenByName = null;
		this.hiddenReason = null;
		this.hiddenAt = null;
	}

}
