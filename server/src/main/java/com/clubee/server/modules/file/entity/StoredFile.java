package com.clubee.server.modules.file.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.file.api.FileCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "stored_file")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoredFile extends BaseEntity {

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 30)
	private FileCategory category;

	@Column(name = "owner_account_id", nullable = false, updatable = false)
	private UUID ownerAccountId;

	@Column(name = "content_type", nullable = false, updatable = false, length = 100)
	private String contentType;

	@Column(name = "size_bytes", nullable = false, updatable = false)
	private long sizeBytes;

	@Column(name = "object_key", nullable = false, updatable = false, length = 200)
	private String objectKey;

	public static StoredFile of(FileCategory category, UUID ownerAccountId, String contentType, long sizeBytes,
			String objectKey) {
		StoredFile file = new StoredFile();
		file.category = category;
		file.ownerAccountId = ownerAccountId;
		file.contentType = contentType;
		file.sizeBytes = sizeBytes;
		file.objectKey = objectKey;
		return file;
	}

}
