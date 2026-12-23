package com.clubee.server.modules.document.entity;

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
@Table(name = "club_document_version")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentVersion extends BaseEntity {

	@Column(name = "document_id", nullable = false, updatable = false)
	private UUID documentId;

	@Column(name = "version_number", nullable = false, updatable = false)
	private int versionNumber;

	@Column(name = "file_id", nullable = false, updatable = false)
	private UUID fileId;

	@Column(name = "file_name", nullable = false, length = 255, updatable = false)
	private String fileName;

	@Column(name = "file_size", nullable = false, updatable = false)
	private long fileSize;

	@Column(name = "content_type", nullable = false, length = 120, updatable = false)
	private String contentType;

	@Column(name = "note", nullable = false, length = 500, updatable = false)
	private String note;

	@Column(name = "uploaded_by", nullable = false, updatable = false)
	private UUID uploadedBy;

	@Column(name = "uploaded_by_name", nullable = false, length = 120, updatable = false)
	private String uploadedByName;

	@Column(name = "uploaded_at", nullable = false, updatable = false)
	private Instant uploadedAt;

	public static DocumentVersion of(
			UUID documentId,
			int versionNumber,
			UUID fileId,
			String fileName,
			long fileSize,
			String contentType,
			String note,
			UUID uploadedBy,
			String uploadedByName,
			Instant uploadedAt) {
		DocumentVersion ver = new DocumentVersion();
		ver.documentId = documentId;
		ver.versionNumber = versionNumber;
		ver.fileId = fileId;
		ver.fileName = fileName;
		ver.fileSize = fileSize;
		ver.contentType = contentType;
		ver.note = note;
		ver.uploadedBy = uploadedBy;
		ver.uploadedByName = uploadedByName;
		ver.uploadedAt = uploadedAt;
		return ver;
	}

}
