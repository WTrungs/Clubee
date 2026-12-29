package com.clubee.server.modules.document.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record DocumentDetailResponse(
		UUID id,
		String title,
		String fileName,
		long fileSize,
		String contentType,
		DocumentOwnerRef owner,
		DocumentTermRef term,
		List<String> tags,
		String visibility,
		DocumentPersonRef uploadedBy,
		Instant uploadedAt,
		int currentVersion,
		List<String> allowedActions,
		DocumentHiddenInfo hidden,
		long version,
		String description,
		List<DocumentVersionResponse> versions) {

}
