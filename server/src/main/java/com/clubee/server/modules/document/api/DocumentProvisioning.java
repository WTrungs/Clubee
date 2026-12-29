package com.clubee.server.modules.document.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface DocumentProvisioning {

	boolean exists(UUID clubId, String title);

	UUID createDocumentIfMissing(SeedDocument spec);

	void addVersion(UUID documentId, UUID clubId, UUID fileId, String fileName, long fileSize, String contentType,
		String note, UUID uploadedBy, String uploadedByName, Instant uploadedAt, List<String> tags);

	record SeedDocument(
		UUID clubId,
		String title,
		String description,
		String ownerType,
		UUID ownerId,
		String ownerName,
		UUID termId,
		String termName,
		String visibility,
		UUID createdBy,
		String createdByName,
		UUID fileId,
		String fileName,
		long fileSize,
		String contentType,
		String v1Note,
		Instant uploadedAt,
		List<String> tags) {
	}

}
